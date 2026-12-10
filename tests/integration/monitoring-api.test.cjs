const { test, before } = require("node:test");
const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");
const base = process.env.MONITORING_API_TEST_URL;
const database = process.env.MONITORING_API_TEST_DB;
const enabled = Boolean(base && database);
const integration = (name, fn) => test(name, { skip: !enabled }, fn);
let official, responsible, administrator, authority, companyId, trips;

function sql(statement) {
  assert.match(database, /^[a-f0-9]{12,64}$/);
  return execFileSync("docker", ["exec", "-i", database, "psql", "-U", "postgres", "-d", "monitoring_api_test", "-v", "ON_ERROR_STOP=1", "-At"],
    { input: statement, encoding: "utf8" }).trim();
}
async function request(path, token = official) {
  const response = await fetch(`${base}/api${path}`, { headers: token ? { Authorization: `Bearer ${token}` } : {} });
  return { response, data: await response.json() };
}
async function login(email) {
  const response = await fetch(`${base}/api/auth/login`, { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ email, password: "Demo1234" }) });
  assert.equal(response.status, 200);
  const data = await response.json(); assert.equal(typeof data.token, "string"); return data.token;
}
before(async () => {
  if (!enabled) return;
  assert.equal(sql("select current_database();"), "monitoring_api_test");
  sql(`insert into app_user(national_id, email, password_hash, active)
       select 'm-' || r.role::text, lower(r.role::text) || '@monitoring.example.invalid', u.password_hash, true
       from app_role r cross join app_user u
       where r.role in ('OFFICIAL','ADMINISTRATOR','AUTHORITY') and u.email = 'responsable@demo.carga.uy';
       insert into app_user_role(user_id, role_id)
       select u.id, r.id from app_user u join app_role r on u.email = lower(r.role::text) || '@monitoring.example.invalid';`);
  official = await login("official@monitoring.example.invalid");
  administrator = await login("administrator@monitoring.example.invalid");
  authority = await login("authority@monitoring.example.invalid");
  responsible = await login("responsable@demo.carga.uy");
  companyId = Number(sql("select id from company where registration_number = '900000000091';"));
  const result = await request(`/monitoring/trips?companyId=${companyId}&size=100`);
  assert.equal(result.response.status, 200);
  trips = new Map(result.data.items.map(trip => [trip.guide.clientIndustry, trip]));
});

integration("CU-22: official-only authorization applies to list and detail", async () => {
  for (const path of ["/monitoring/trips", `/monitoring/trips/${trips.get("MONITORING_TEST_1").id}`]) {
    assert.equal((await request(path, null)).response.status, 401);
    for (const token of [responsible, administrator, authority]) assert.equal((await request(path, token)).response.status, 403);
    assert.equal((await request(path)).response.status, 200);
  }
});

integration("CU-22: pagination is stable and active trips precede finished trips", async () => {
  const { response, data } = await request(`/monitoring/trips?companyId=${companyId}&size=2&page=0`);
  assert.equal(response.status, 200); assert.equal(response.headers.get("cache-control"), "no-store");
  assert.equal(data.total, 4); assert.equal(data.page, 0); assert.equal(data.size, 2);
  assert.deepEqual(data.items.map(t => t.guide.clientIndustry), ["MONITORING_TEST_4", "MONITORING_TEST_1"]);
  const second = (await request(`/monitoring/trips?companyId=${companyId}&size=2&page=1`)).data;
  assert.deepEqual(second.items.map(t => t.status), ["ASSIGNED", "FINISHED"]);
  assert.equal((await request(`/monitoring/trips?companyId=${companyId}&page=99`)).data.items.length, 0);
  const all = (await request("/monitoring/trips?size=100")).data.items;
  assert.ok(all.some(t => t.company.id !== companyId && t.guide.clientIndustry === "MONITORING_TEST_5"));
});

integration("CU-22: combined filters use the inclusive guide date in Uruguay", async () => {
  const { data } = await request(`/monitoring/trips?companyId=${companyId}&from=2026-11-12&to=2026-11-12`);
  assert.equal(data.total, 2);
  assert.deepEqual(data.items.map(t => t.guide.clientIndustry), ["MONITORING_TEST_4", "MONITORING_TEST_2"]);
  const filtered = (await request(`/monitoring/trips?companyId=${companyId}&status=FINISHED&from=2026-11-12&to=2026-11-12`)).data;
  assert.equal(filtered.total, 1); assert.equal(filtered.items[0].status, "FINISHED");
  assert.equal((await request("/monitoring/trips?companyId=99999999")).data.total, 0);
});

integration("CU-22: detail contains its guide, events, weighings, last position and current cases", async () => {
  const id = trips.get("MONITORING_TEST_1").id;
  const { response, data } = await request(`/monitoring/trips/${id}`);
  assert.equal(response.status, 200);
  assert.deepEqual(Object.keys(data).sort(), ["cases", "events", "lastPosition", "trip", "weighings"]);
  assert.equal(data.trip.guide.origin, "Test origin 1"); assert.equal(data.trip.guide.cargoVolume, 12.5);
  assert.match(data.trip.guide.guideAt, /^2026-11-10T/);
  assert.match(data.events[0].eventAt, /^2026-11-12T/);
  assert.equal(data.trip.company.id, companyId); assert.equal(data.trip.vehicle.licensePlate, "MONITOR 1");
  assert.deepEqual(data.events.map(e => e.type), ["TRIP_START", "INCIDENT"]);
  assert.equal(data.weighings.length, 2); assert.equal(data.weighings[0].recordedWeight, 50000);
  assert.equal(data.lastPosition.latitude, -34.9); assert.equal(data.lastPosition.longitude, -56.2);
  assert.deepEqual(data.cases.map(c => c.status), ["CONFIRMED", "DETECTED"]);
  assert.ok(!JSON.stringify(data).includes("Unlinked"));
});

integration("CU-22: absent collections and unknown trips have explicit responses", async () => {
  const { data } = await request(`/monitoring/trips/${trips.get("MONITORING_TEST_3").id}`);
  assert.deepEqual(data.events, []); assert.deepEqual(data.weighings, []); assert.deepEqual(data.cases, []);
  assert.equal(data.lastPosition, null); assert.equal(data.trip.startedAt, null);
  assert.equal((await request("/monitoring/trips/99999999")).response.status, 404);
  assert.equal((await request("/monitoring/trips/0")).response.status, 400);
});

integration("CU-22: malformed filters and unbounded pagination are rejected", async () => {
  for (const query of ["status=OTHER", "companyId=0", "companyId=1%20OR%201=1", "from=2026-02-30", "from=2026-11-12&to=2026-11-11", "page=-1", "size=0", "size=101", "page=2147483647&size=100"]) {
    const { response, data } = await request(`/monitoring/trips?${query}`);
    assert.equal(response.status, 400, query); assert.equal(data.error, "VALIDATION_ERROR");
  }
});

integration("Week 05 screens are served and node management stays isolated in the backoffice", async () => {
  for (const page of ["frontoffice/funcionarios/monitoreo.html", "backoffice/administradores/nodos.html"]) {
    const response = await fetch(`${base}/${page}`); assert.equal(response.status, 200);
    const html = await response.text(); assert.ok(html.includes("semana05-demo.js"));
    assert.ok(html.includes(page.includes("funcionarios") ? 'data-roles="OFFICIAL"' : 'data-roles="ADMINISTRATOR"'));
  }
});
