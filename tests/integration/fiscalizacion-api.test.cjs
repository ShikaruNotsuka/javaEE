const { test, before } = require("node:test");
const assert = require("node:assert/strict");
const { execFileSync } = require("node:child_process");

const base = process.env.FISCALIZACION_API_TEST_URL;
const database = process.env.FISCALIZACION_API_TEST_DB;
const enabled = Boolean(base && database);
const integration = (name, fn) => test(name, { skip: !enabled }, fn);

let officialToken;
let adminToken;
let fisc0801Id;
let fisc0901Id;
let fisc0902Id;
let fisc1001Id;
let fisc1801Id;
let fisc1801TripId;

function sql(statement) {
  assert.match(database, /^[a-f0-9]{12,64}$/);
  return execFileSync(
    "docker",
    ["exec", "-i", database, "psql", "-U", "postgres", "-d", "fiscalizacion_api_test", "-v", "ON_ERROR_STOP=1", "-At"],
    { input: statement, encoding: "utf8" }
  ).trim();
}

async function apiRequest(path, { method = "GET", token = officialToken, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const response = await fetch(`${base}/api${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined
  });
  const text = await response.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = text;
  }
  return { response, data };
}

async function login(email) {
  const { response, data } = await apiRequest("/auth/login", {
    method: "POST",
    token: null,
    body: { email, password: "Demo1234" }
  });
  assert.equal(response.status, 200);
  assert.equal(typeof data.token, "string");
  return data.token;
}

before(async () => {
  if (!enabled) return;
  assert.equal(sql("select current_database();"), "fiscalizacion_api_test");

  // Crear usuarios OFFICIAL y ADMINISTRATOR con el mismo hash de Demo1234
  sql(`
    insert into app_user(national_id, email, password_hash, active)
    select 'f-' || r.role::text, lower(r.role::text) || '@fisc.example.invalid', u.password_hash, true
    from app_role r cross join app_user u
    where r.role in ('OFFICIAL', 'ADMINISTRATOR') and u.email = 'responsable@demo.carga.uy'
    on conflict (email) do nothing;

    insert into app_user_role(user_id, role_id)
    select u.id, r.id
    from app_user u
    join app_role r on u.email = lower(r.role::text) || '@fisc.example.invalid'
    on conflict (user_id, role_id) do nothing;
  `);

  officialToken = await login("official@fisc.example.invalid");
  adminToken = await login("administrator@fisc.example.invalid");

  fisc0801Id = Number(sql("select id from vehicle where license_plate = 'FISC 0801';"));
  fisc0901Id = Number(sql("select id from vehicle where license_plate = 'FISC 0901';"));
  fisc0902Id = Number(sql("select id from vehicle where license_plate = 'FISC 0902';"));
  fisc1001Id = Number(sql("select id from vehicle where license_plate = 'FISC 1001';"));
  fisc1801Id = Number(sql("select id from vehicle where license_plate = 'FISC 1801';"));
  fisc1801TripId = Number(sql(`select id from trip where vehicle_id = ${fisc1801Id} limit 1;`));
});

integration("FT-CU07-01 / 02 / 03: pesaje correcto, balanza caída (modo degradado) y pesaje duplicado", async () => {
  // 1. Balanza inalcanzable -> modo degradado (devuelve 200 con [] o sincroniza sin error 500)
  const { response: syncResp } = await apiRequest("/balanzas/sincronizar", {
    method: "POST",
    token: officialToken
  });
  assert.equal(syncResp.status, 200);

  // 2. Pesaje duplicado: el índice uq_weighing_node_plate_recorded_at impide duplicar el mismo pesaje
  const beforeCount = Number(sql(`select count(*) from weighing where vehicle_id = ${fisc0801Id} and toll_name = 'DEMO-CU-08';`));
  assert.equal(beforeCount, 1);

  sql(`
    insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
    select peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at
    from weighing
    where vehicle_id = ${fisc0801Id} and toll_name = 'DEMO-CU-08'
    on conflict do nothing;
  `);

  const afterCount = Number(sql(`select count(*) from weighing where vehicle_id = ${fisc0801Id} and toll_name = 'DEMO-CU-08';`));
  assert.equal(afterCount, 1);
});

integration("FT-CU08-01 / 02 / 03 / 04: exceso de carga por debajo, en el umbral, por encima y después de cambiar el umbral (CU-18)", async () => {
  // Asegurar umbral OVERWEIGHT_TOLERANCE_KG en 0 kg
  const { response: resetParamResp } = await apiRequest("/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG", {
    method: "PUT",
    token: adminToken,
    body: { value: 0 }
  });
  assert.equal(resetParamResp.status, 200);

  // 1. Por debajo del umbral (40500 kg < 42000 kg) -> no genera caso
  const belowId = Number(sql(`
    insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
    values (1, ${fisc0801Id}, 'FISC 0801', null, 'TEST-BELOW', 40500.00, now() - interval '5 minutes')
    returning id;
  `));
  const { response: belowResp, data: belowCases } = await apiRequest(`/inspection-cases/evaluate/weighing/${belowId}`, {
    method: "POST"
  });
  assert.equal(belowResp.status, 200);
  assert.equal(belowCases.filter(c => c.caseType === "OVERWEIGHT").length, 0);

  // 2. Exactamente en el umbral (42000 kg == 42000 kg) -> no genera caso
  const exactId = Number(sql(`
    insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
    values (1, ${fisc0801Id}, 'FISC 0801', null, 'TEST-EXACT', 42000.00, now() - interval '4 minutes')
    returning id;
  `));
  const { response: exactResp, data: exactCases } = await apiRequest(`/inspection-cases/evaluate/weighing/${exactId}`, {
    method: "POST"
  });
  assert.equal(exactResp.status, 200);
  assert.equal(exactCases.filter(c => c.caseType === "OVERWEIGHT").length, 0);

  // 3. Por encima del umbral (50000 kg > 42000 kg en DEMO-CU-08) -> genera caso OVERWEIGHT
  const demoWeighingId = Number(sql(`select id from weighing where vehicle_id = ${fisc0801Id} and toll_name = 'DEMO-CU-08' limit 1;`));
  const { response: aboveResp, data: aboveCases } = await apiRequest(`/inspection-cases/evaluate/weighing/${demoWeighingId}`, {
    method: "POST"
  });
  assert.equal(aboveResp.status, 200);
  const overweightCases = aboveCases.filter(c => c.caseType === "OVERWEIGHT");
  assert.equal(overweightCases.length, 1);
  assert.match(overweightCases[0].evidence, /50000/);

  // 4. Después de cambiar el umbral (CU-18):
  // Con tolerancia = 3000 kg (máximo 45000 kg), un pesaje de 44500 kg NO genera caso;
  // al bajar la tolerancia a 1000 kg (máximo 43000 kg), el mismo pesaje de 44500 kg SÍ genera caso.
  await apiRequest("/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG", {
    method: "PUT",
    token: adminToken,
    body: { value: 3000 }
  });
  const thresholdWeighingId = Number(sql(`
    insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
    values (1, ${fisc0801Id}, 'FISC 0801', null, 'TEST-THRESHOLD-CU18', 44500.00, now() - interval '3 minutes')
    returning id;
  `));
  const { data: withHighTol } = await apiRequest(`/inspection-cases/evaluate/weighing/${thresholdWeighingId}`, {
    method: "POST"
  });
  assert.equal(withHighTol.filter(c => c.caseType === "OVERWEIGHT").length, 0);

  await apiRequest("/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG", {
    method: "PUT",
    token: adminToken,
    body: { value: 1000 }
  });
  const { data: withLowTol } = await apiRequest(`/inspection-cases/evaluate/weighing/${thresholdWeighingId}`, {
    method: "POST"
  });
  assert.equal(withLowTol.filter(c => c.caseType === "OVERWEIGHT").length, 1);
});

integration("FT-CU09-01 / 02 / 03: permiso vigente, permiso vencido e ITV vencida", async () => {
  await apiRequest("/inspection-cases/evaluate", { method: "POST" });

  // 1. Permiso e ITV vigentes (FISC 0801) -> 0 casos EXPIRED_PERMIT
  const { data: validCases } = await apiRequest(`/inspection-cases?caseType=EXPIRED_PERMIT&vehicleId=${fisc0801Id}`);
  assert.equal(validCases.length, 0);

  // 2. Permiso vencido (FISC 0902) -> 1 caso EXPIRED_PERMIT mencionando permiso nacional de circulacion
  const { data: expiredPermitCases } = await apiRequest(`/inspection-cases?caseType=EXPIRED_PERMIT&vehicleId=${fisc0902Id}`);
  assert.equal(expiredPermitCases.length, 1);
  assert.match(expiredPermitCases[0].evidence, /permiso nacional de circulacion/i);

  // 3. ITV vencida (FISC 0901) -> 1 caso EXPIRED_PERMIT mencionando ITV vencida
  const { data: expiredItvCases } = await apiRequest(`/inspection-cases?caseType=EXPIRED_PERMIT&vehicleId=${fisc0901Id}`);
  assert.equal(expiredItvCases.length, 1);
  assert.match(expiredItvCases[0].evidence, /ITV vencida/i);
});

integration("FT-CU10-01 / 02: viaje con guía vs movimiento sin viaje", async () => {
  await apiRequest("/inspection-cases/evaluate", { method: "POST" });

  // 1. Vehículo con viaje activo y guía válida (FISC 0901) -> 0 casos UNDECLARED_TRIP
  const { data: withGuideCases } = await apiRequest(`/inspection-cases?caseType=UNDECLARED_TRIP&vehicleId=${fisc0901Id}`);
  assert.equal(withGuideCases.length, 0);

  // 2. Vehículo con movimiento sin viaje (FISC 1001) -> 1 único caso UNDECLARED_TRIP deduplicado en el día
  const { data: withoutTripCases } = await apiRequest(`/inspection-cases?caseType=UNDECLARED_TRIP&vehicleId=${fisc1001Id}`);
  assert.equal(withoutTripCases.length, 1);
});

integration("FT-CU18C-01 / 02 / 03: desvío de ruta dentro del umbral, fuera del umbral y después de cambiarlo", async () => {
  // Limpiar cualquier caso previo de ROUTE_DEVIATION de FISC 1801 para probar paso a paso
  sql(`delete from inspection_case where vehicle_id = ${fisc1801Id} and case_type = 'ROUTE_DEVIATION';`);

  // Configurar umbral de desvío de ruta en 5.0 km
  const { response: paramResp } = await apiRequest("/admin/inspection-parameters/ROUTE_DEVIATION_TOLERANCE_KM", {
    method: "PUT",
    token: adminToken,
    body: { value: 5 }
  });
  assert.equal(paramResp.status, 200);

  // 1. Posición sobre la ruta en Libertad (-34.6750, -56.6180 -> 0 km <= 5 km) -> NO genera caso
  const onRoutePosId = Number(sql(`
    select id from tracking_position
    where vehicle_id = ${fisc1801Id} and latitude = -34.6750 and longitude = -56.6180
    limit 1;
  `));
  const { data: onRouteCases } = await apiRequest(`/inspection-cases/evaluate/tracking/${onRoutePosId}`, {
    method: "POST"
  });
  assert.equal(onRouteCases.filter(c => c.caseType === "ROUTE_DEVIATION").length, 0);

  // 2. Posición levemente desviada (~2.22 km al norte de Libertad: -34.6550, -56.6180)
  //    Con umbral de 5.0 km -> dentro del umbral (NO genera caso)
  const slightPosId = Number(sql(`
    insert into tracking_position (peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at)
    values (101, ${fisc1801Id}, ${fisc1801TripId}, -34.6550, -56.6180, now() - interval '2 minutes')
    returning id;
  `));
  const { data: within5KmCases } = await apiRequest(`/inspection-cases/evaluate/tracking/${slightPosId}`, {
    method: "POST"
  });
  assert.equal(within5KmCases.filter(c => c.caseType === "ROUTE_DEVIATION").length, 0);

  // 3. Cambiar el umbral a 1.0 km (CU-18) -> ahora la misma posición a ~2.22 km está FUERA del umbral y genera caso
  await apiRequest("/admin/inspection-parameters/ROUTE_DEVIATION_TOLERANCE_KM", {
    method: "PUT",
    token: adminToken,
    body: { value: 1 }
  });
  const { data: outside1KmCases } = await apiRequest(`/inspection-cases/evaluate/tracking/${slightPosId}`, {
    method: "POST"
  });
  const deviationCases = outside1KmCases.filter(c => c.caseType === "ROUTE_DEVIATION");
  assert.equal(deviationCases.length, 1);
  assert.equal(deviationCases[0].tripId, fisc1801TripId);

  // 4. Evaluar la posición de San José (-34.3375, -56.7136 a ~38 km) en el mismo viaje no duplica el caso (1 por viaje)
  const farPosId = Number(sql(`
    select id from tracking_position
    where vehicle_id = ${fisc1801Id} and latitude = -34.3375 and longitude = -56.7136
    limit 1;
  `));
  const { data: farCases } = await apiRequest(`/inspection-cases/evaluate/tracking/${farPosId}`, {
    method: "POST"
  });
  const farDeviationCases = farCases.filter(c => c.caseType === "ROUTE_DEVIATION");
  assert.equal(farDeviationCases.length, 1);
  assert.equal(farDeviationCases[0].id, deviationCases[0].id);
});
