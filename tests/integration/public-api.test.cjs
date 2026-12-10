const test = require("node:test");
const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");

const base = process.env.PUBLIC_API_TEST_URL;
const database = process.env.PUBLIC_API_TEST_DB;
const enabled = Boolean(base && database);
const integration = (name, fn) => test(name, { skip: !enabled }, fn);
const keys = (value) => Object.keys(value).sort();
const suppressed = (value) => {
  assert.equal(value.suppressed, true);
  assert.equal(value.count, null);
};

async function request(path, headers = {}) {
  const response = await fetch(`${base}/api/public/${path}`, { headers });
  return { response, data: await response.json() };
}

function sql(statement) {
  // The runner supplies a fresh container ID, never a shared development database.
  assert.match(database, /^[a-f0-9]{12,64}$/);
  return execFileSync("docker", ["exec", "-i", database, "psql", "-U", "postgres", "-d", "public_api_test", "-v", "ON_ERROR_STOP=1", "-At"],
    { input: statement, encoding: "utf8" }).trim();
}

integration("CU-25: anonymous responses distinguish current, expired, absent and future permits without private fields", async () => {
  for (const [rut, state, active] of [
    ["900000000001", "VALID", true], ["900000000006", "EXPIRED", false],
    ["900000000007", "NO_PERMITS", false], ["900000000008", "NOT_YET_VALID", false]
  ]) {
    const { response, data } = await request(`companies/${rut}/permits`);
    assert.equal(response.status, 200);
    assert.equal(response.headers.get("cache-control"), "no-store");
    assert.deepEqual(keys(data), ["enabled", "permitsStatus"]);
    assert.deepEqual(data, { enabled: active, permitsStatus: state });
  }
});

integration("CU-25: expiry includes today in Uruguay; mixed permits report expired", async () => {
  sql(`update vehicle set permit_expiration_at = date_trunc('day', now() at time zone 'America/Montevideo') at time zone 'America/Montevideo'
       where company_id = (select id from company where registration_number = '900000000006');`);
  assert.equal((await request("companies/900000000006/permits")).data.permitsStatus, "VALID");
  sql(`update vehicle set permit_expiration_at = now() - interval '3 days'
       where company_id = (select id from company where registration_number = '900000000006');
       insert into vehicle(company_id, license_plate, brand, model, weight, load_capacity, permit_number, itv_expiration_at, permit_start_at, permit_expiration_at)
       select company_id, 'TEST MIXED', brand, model, weight, load_capacity, 'PRIVATE-MIXED', now() + interval '1 year', now() - interval '1 year', now() + interval '1 year'
       from vehicle where license_plate = 'TEST 6';`);
  assert.equal((await request("companies/900000000006/permits")).data.permitsStatus, "EXPIRED");
});

integration("Public endpoints return clear 400/404 errors and accept an expired token", async () => {
  for (const [path, status, code] of [
    ["companies/999999999999/permits", 404, "COMPANY_NOT_FOUND"],
    ["companies/invalid/permits", 400, "INVALID_REGISTRATION_NUMBER"],
    ["companies/1234567890123/permits", 400, "INVALID_REGISTRATION_NUMBER"],
    ["statistics?year=invalid", 400, "INVALID_YEAR"],
    ["statistics?year=1999", 400, "INVALID_YEAR"],
    ["statistics?year=9999", 400, "INVALID_YEAR"]
  ]) {
    const result = await request(path);
    assert.equal(result.response.status, status);
    assert.deepEqual(keys(result.data), ["error", "message"]);
    assert.equal(result.data.error, code);
    assert.equal(typeof result.data.message, "string");
  }
  assert.equal((await request("companies/900000000001/permits", { Authorization: "Bearer expired" })).response.status, 200);
  const privateResponse = await fetch(`${base}/api/company-applications/companies`);
  assert.equal(privateResponse.status, 401);
});

integration("CU-24: groups of four and empty groups never expose counts or identifying fields", async () => {
  const { response, data } = await request("statistics");
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(keys(data), ["completedTrips", "enabledCompanies", "enabledVehicles", "minimumCompanyCount", "snapshotDate", "year"]);
  assert.equal(data.minimumCompanyCount, 5);
  for (const metric of [data.enabledCompanies, data.enabledVehicles]) {
    assert.deepEqual(keys(metric), ["count", "suppressed"]);
    suppressed(metric);
  }
  assert.equal(data.completedTrips.length, Number(data.snapshotDate.slice(5, 7)) - 1);
  for (const month of data.completedTrips) {
    assert.deepEqual(keys(month), ["count", "period", "suppressed"]);
    suppressed(month);
  }
});

integration("CU-24: exactly five contributors publish five trips once; a single driver stays protected", async () => {
  sql(`update company set active = true where registration_number = '900000000005';
       insert into trip_event(trip_id, event_type, event_at)
       select t.id, 'TRIP_END', (date_trunc('month', now() at time zone 'America/Montevideo') at time zone 'America/Montevideo') - interval '2 hours'
       from trip t join guide g on g.id = t.guide_id join vehicle v on v.id = t.vehicle_id join company c on c.id = v.company_id
       where c.registration_number = '900000000005' and g.client_industry = 'TEST-LAST';`);
  const { data } = await request("statistics", { Authorization: "Bearer expired" });
  assert.deepEqual(data.enabledCompanies, { count: 5, suppressed: false });
  assert.deepEqual(data.enabledVehicles, { count: 5, suppressed: false });
  // Query the right year even during January/February.
  const previousMonth = sql("select to_char((now() at time zone 'America/Montevideo') - interval '1 month', 'YYYY-MM');");
  const twoMonthsAgo = sql("select to_char((now() at time zone 'America/Montevideo') - interval '2 months', 'YYYY-MM');");
  const lastYear = await request(`statistics?year=${previousMonth.slice(0, 4)}`);
  const lastMonth = lastYear.data.completedTrips.find(m => m.period === previousMonth);
  assert.deepEqual(lastMonth, { period: previousMonth, count: 5, suppressed: false });
  const earlierYear = await request(`statistics?year=${twoMonthsAgo.slice(0, 4)}`);
  suppressed(earlierYear.data.completedTrips.find(m => m.period === twoMonthsAgo));
});

integration("CU-24: expired ITV and future permits remove vehicles from the published group", async () => {
  sql("update vehicle set itv_expiration_at = now() - interval '3 days' where license_plate = 'TEST 5';");
  const { data } = await request("statistics");
  assert.deepEqual(data.enabledCompanies, { count: 5, suppressed: false });
  suppressed(data.enabledVehicles);
  sql("update vehicle set itv_expiration_at = now() + interval '1 year', permit_start_at = now() + interval '2 days' where license_plate = 'TEST 5';");
  suppressed((await request("statistics")).data.enabledVehicles);
  sql("update vehicle set permit_start_at = now() - interval '1 year' where license_plate = 'TEST 5';");
});

integration("Both public screens are linked from the home page and served without login", async () => {
  const home = await (await fetch(`${base}/index.html`)).text();
  for (const page of ["publico.html", "permisos.html"]) {
    assert.ok(home.includes(`href="${page}"`));
    const response = await fetch(`${base}/${page}`);
    assert.equal(response.status, 200);
    const html = await response.text();
    assert.ok(html.includes('src="assets/js/publico.js"'));
    assert.ok(!html.includes('src="assets/js/auth.js"'));
  }
});
