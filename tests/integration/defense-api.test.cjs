const { test } = require("node:test");
const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");
const base = process.env.MONITORING_API_TEST_URL, database = process.env.MONITORING_API_TEST_DB;
const enabled = Boolean(base && database);
function sql(statement) {
  assert.match(database, /^[a-f0-9]{12,64}$/);
  return execFileSync("docker", ["exec", "-i", database, "psql", "-U", "postgres", "-d", "monitoring_api_test", "-v", "ON_ERROR_STOP=1", "-At"], {input: statement, encoding: "utf8"}).trim();
}
async function login(email) {
  const r = await fetch(`${base}/api/auth/login`, {method:"POST", headers:{"Content-Type":"application/json"}, body:JSON.stringify({email, password:"Demo1234"})});
  assert.equal(r.status, 200); return (await r.json()).token;
}
async function req(path, token, method="GET", body) {
  const r = await fetch(`${base}/api${path}`, {method, headers:{Authorization:`Bearer ${token}`, "Content-Type":"application/json"}, ...(body ? {body:JSON.stringify(body)} : {})});
  const text = await r.text(); let data; try { data = JSON.parse(text); } catch { data = text; } return {status:r.status, data};
}
test("Descargo: vencimiento, aislamiento, presentacion, auditoria y confirmacion por HTTP", {skip: !enabled}, async () => {
  assert.equal(sql("select current_database()"), "monitoring_api_test");
  const official = await login("official@monitoring.example.invalid");
  const responsible = await login("responsable@demo.carga.uy");
  const admin = await login("administrator@monitoring.example.invalid");
  const vehicle = Number(sql("select v.id from vehicle v join company c on c.id=v.company_id where c.registration_number='210000000019' order by v.id limit 1"));
  assert.ok(vehicle > 0);
  const param = await req("/admin/inspection-parameters/DEFENSE_PERIOD_DAYS", admin, "PUT", {value: 12}); assert.equal(param.status, 200, JSON.stringify(param));
  const created = await req("/inspection-cases", official, "POST", {vehicleId:vehicle, caseType:"DEFENSE_INTEGRATION", evidence:"test"});
  assert.equal(created.status, 201, JSON.stringify(created)); assert.equal(created.data.status, "IN_RESPONSE_PERIOD");
  const id = created.data.id;
  assert.equal(sql(`select extract(day from deadline_at-originated_at)::int from inspection_case where id=${Number(id)}`), "12");
  assert.equal((await req(`/inspection-cases/${id}/confirm`, official, "POST", {})).status, 409);
  assert.equal((await req(`/inspection-cases/${id}/defense`, official, "POST", {content:"no"})).status, 403);
  const submission = await req(`/inspection-cases/${id}/defense`, responsible, "POST", {content:"El peso registrado es incorrecto."});
  assert.equal(submission.status, 200, JSON.stringify(submission)); assert.equal(submission.data.defenseContent, "El peso registrado es incorrecto.");
  assert.equal((await req(`/inspection-cases/${id}/defense`, responsible, "POST", {content:"duplicado"})).status, 409);
  const detail = await req(`/inspection-cases/${id}`, official); assert.equal(detail.data.defenseContent, "El peso registrado es incorrecto.");
  assert.equal(sql(`select count(*) from defense_statement where inspection_case_id=${Number(id)}`), "1");
  assert.equal(sql(`select count(*) from inspection_case_action where inspection_case_id=${Number(id)} and action='DEFENSE_SUBMITTED' and performed_by_user_id is not null`), "1");
  const resolution = await req(`/inspection-cases/${id}/confirm`, official, "POST", {reason:"Revisado"}); assert.equal(resolution.status, 200, JSON.stringify(resolution)); assert.equal(resolution.data.status, "CONFIRMED");
});
