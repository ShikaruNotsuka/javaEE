const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const { webcrypto } = require("node:crypto");
const webRoot = path.resolve(__dirname, "../../carga-web/src/main/webapp");
const settle = () => new Promise(resolve => setImmediate(resolve));
const response = (data, status = 200) => ({ status, ok: status >= 200 && status < 300, json: async () => data });
const trip = {
  id: 31, status: "IN_PROGRESS", company: { id: 2, tradeName: "Company B", registrationNumber: "210000000020", active: true },
  vehicle: { id: 5, licensePlate: "MONITOR 5" }, guide: { id: 7, origin: "Origin", destination: "Destination", clientIndustry: "Grains", cargoVolume: 12.5, guideAt: "2026-11-12T08:00:00-03:00" },
  startedAt: "2026-11-12T09:00:00-03:00", finishedAt: null
};
const detail = { trip, events: [{ id: "e1", type: "TRIP_START", eventAt: trip.startedAt, description: "Started" }],
  weighings: [{ id: 1, nodeName: "Scale", tollName: "Toll", recordedWeight: 50000, recordedAt: "2026-11-12T09:10:00-03:00" }],
  lastPosition: { latitude: -34.8, longitude: -56.1, nodeName: "GPS", recordedAt: "2026-11-12T09:20:00-03:00" },
  cases: [{ id: 501, caseType: "EXCESS_WEIGHT", status: "DETECTED", evidence: "Evidence", originatedAt: trip.startedAt }] };
const node = { id: 101, name: "GPS test", nodeType: "TRACKING", active: true, lastSeenAt: null, vehicleId: 5, baseUrl: null };

function boot({ page = "monitoring", mode = "api", role = ["nodes", "parameters"].includes(page) ? "ADMINISTRATOR" : "OFFICIAL", search = "", respond, inbox = false } = {}) {
  const file = page === "mis-infracciones"
    ? "frontoffice/ciudadanos/infracciones.html"
    : page === "monitoring"
    ? "frontoffice/funcionarios/monitoreo.html"
    : page === "infracciones"
      ? "frontoffice/funcionarios/infracciones.html"
      : page === "fiscalizacion"
        ? "frontoffice/funcionarios/fiscalizacion.html"
        : page === "parameters"
          ? "backoffice/administradores/parametros-fiscalizacion.html"
          : "backoffice/administradores/nodos.html";
  const scope = ["nodes", "parameters"].includes(page) ? "backoffice" : "frontoffice";
  const nodes = new Map(); const created = []; const requests = []; const storage = new Map(); const copied = [];
  let serverParameters = [
    { key: "OVERWEIGHT_TOLERANCE_KG", name: "Exceso", description: "Umbral de CU-08",
      value: 0, unit: "kg", minValue: 0, maxValue: 45000, history: [] },
    { key: "ROUTE_DEVIATION_TOLERANCE_KM", name: "Desvío", description: "Umbral de ruta",
      value: 0, unit: "km", minValue: 0, maxValue: 571, history: [] }
  ];
  const windowListeners = {}; const documentListeners = {};
  function element(tag = "div", id = "") {
    const value = { tag, id, value: "", textContent: "", className: "", hidden: false, disabled: false, checked: false, open: false,
      children: [], listeners: {}, dataset: {},
      addEventListener(name, callback) { this.listeners[name] = callback; },
      append(...children) { this.children.push(...children); }, replaceChildren(...children) { this.children = children; },
      setAttribute() {}, focus() {}, select() {}, reset() {}, reportValidity() { return true; },
      showModal() { this.open = true; }, close() { this.open = false; this.listeners.close?.(); }
    }; created.push(value); return value;
  }
  for (const match of fs.readFileSync(path.join(webRoot, file), "utf8").matchAll(/<([a-z][a-z0-9]*)\b([^>]*)>/gi)) {
    const [, tag, attributes] = match; const id = attributes.match(/\bid="([^"]+)"/)?.[1];
    const value = element(tag, id);
    value.hidden = /\bhidden\b/.test(attributes); value.checked = /\bchecked\b/.test(attributes);
    if (id) nodes.set(id, value);
  }
  const location = new URL(`https://example.invalid/carga-uy/${file}${search}`);
  location.replace = () => {};
  const window = { location, addEventListener(name, callback) { windowListeners[name] = callback; },
    history: { pushState(_state, _unused, url) { location.search = new URL(url, location).search; }, replaceState(_state, _unused, url) { location.search = new URL(url, location).search; } } };
  const document = { currentScript: null, visibilityState: "visible", body: { dataset: { scope } },
    getElementById: id => nodes.get(id), querySelector: selector => nodes.get(selector.slice(1)),
    querySelectorAll: selector => selector === "button" ? created.filter(value => value.tag === "button") : [],
    createElement: element, addEventListener(name, callback) { documentListeners[name] = callback; } };
  const key = `carga.uy:/carga-uy/:${scope === "backoffice" ? "backoffice-session" : "session"}`;
  storage.set(key, JSON.stringify({ mode, token: `${scope}.jwt.token`, user: { id: 1, roles: [role], companyId: role === "RESPONSIBLE" ? 2 : null } }));
  const sandbox = { window, document, URL, URLSearchParams, Headers, FormData, Intl, Date, structuredClone,
    btoa, crypto: webcrypto, navigator: { clipboard: { async writeText(value) { copied.push(value); } } },
    sessionStorage: { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, String(value)), removeItem: key => storage.delete(key) },
    async fetch(url, options = {}) {
      if (options.method === "HEAD") return { ok: inbox };
      const parsed = new URL(url); const request = { path: parsed.pathname.replace("/carga-uy/api", ""), query: parsed.searchParams,
        method: options.method || "GET", body: options.body && JSON.parse(options.body), authorization: options.headers.get("Authorization") };
      requests.push(request);
      if (respond) return respond(request);
      if (request.path === "/company-applications/companies") return response([trip.company]);
      if (request.path === "/monitoring/trips") return response({ items: [trip], total: 41, page: Number(request.query.get("page")), size: 20 });
      if (request.path === "/monitoring/trips/31") return response(detail);
      if (request.path === "/admin/nodos") return response([node]);
      if (request.path === "/inspection/vehicles") return response([
        { id: 9, companyId: 4, companyName: "Transportes Demo", licensePlate: "FISC 0901",
          vehicleStatus: "PERMIT_VALID", permitStartOn: "2026-01-01", permitExpiresOn: "2027-01-01",
          itvExpiresOn: "2025-10-15", itvValid: false, openCaseCount: 2 }
      ]);
      if (request.path === "/admin/inspection-parameters" && request.method === "GET") return response(serverParameters);
      const parameterMatch = request.path.match(/^\/admin\/inspection-parameters\/([A-Z_]+)$/);
      if (parameterMatch && request.method === "PUT") {
        const parameter = serverParameters.find(item => item.key === parameterMatch[1]);
        const now = "2026-11-16T12:00:00Z";
        parameter.history.unshift({ changedByEmail: "admin@example.uy", validFrom: now,
          previousValue: parameter.value, value: request.body.value, unit: parameter.unit });
        parameter.value = request.body.value;
        return response(parameter);
      }
      return response({ message: "Not found" }, 404);
    }
  };
  vm.createContext(sandbox);
  const pageScripts = page === "mis-infracciones"
    ? ["mis-infracciones.js"]
    : page === "nodes"
    ? ["nodos-api.js", "backoffice-nodos.js"]
    : page === "infracciones"
      ? ["infracciones.js"]
      : page === "fiscalizacion"
        ? ["fiscalizacion.js"]
        : page === "parameters"
          ? ["parametros-fiscalizacion.js"]
          : ["monitoreo.js"];
  const scripts = ["demo.js", "semana05-demo.js", "api.js", "ui.js", ...pageScripts];
  for (const name of scripts) {
    document.currentScript = { src: `https://example.invalid/carga-uy/assets/js/${name}` };
    vm.runInContext(fs.readFileSync(path.join(webRoot, "assets/js", name), "utf8"), sandbox, { filename: name });
  }
  return { nodes, requests, storage, copied, api: window.CargaApi, document, windowListeners, documentListeners,
    click: id => nodes.get(id).listeners.click(),
    submit: id => nodes.get(id).listeners.submit({ preventDefault() {} }) };
}

test("CU-22: filters and pagination use OFFICIAL JWT and reset to the first page", async () => {
  const app = boot(); await settle();
  assert.ok(app.requests.every(request => request.authorization === "Bearer frontoffice.jwt.token"));
  await app.click("nextPage"); await settle();
  assert.equal(app.requests.at(-1).query.get("page"), "1");
  app.nodes.get("filterStatus").value = "FINISHED"; app.nodes.get("filterCompany").value = "2";
  app.nodes.get("filterFrom").value = "2026-11-01"; app.nodes.get("filterTo").value = "2026-11-12";
  app.nodes.get("filterSize").value = "50";
  app.submit("monitoringFilters"); await settle();
  const last = app.requests.at(-1);
  assert.equal(last.query.get("page"), "0"); assert.equal(last.query.get("companyId"), "2");
  assert.equal(last.query.get("status"), "FINISHED"); assert.equal(last.query.get("size"), "50");
  const count = app.requests.length;
  app.nodes.get("filterFrom").value = "2026-11-13";
  app.submit("monitoringFilters"); await settle();
  assert.equal(app.requests.length, count); assert.match(app.nodes.get("monitoringStatus").textContent, /posterior/);
});

test("CU-22: trip detail renders guide, ordered timeline, last position and cases with available inbox links", async () => {
  const app = boot({ inbox: true }); await settle();
  const row = app.nodes.get("monitoringRows").children[0];
  await row.children.at(-1).children[0].listeners.click(); await settle();
  assert.equal(app.requests.at(-1).path, "/monitoring/trips/31");
  assert.equal(app.nodes.get("detailContent").hidden, false);
  assert.ok(app.nodes.get("guideDetails").children.some(group => group.children[1].textContent === "Company B"));
  const timeline = app.nodes.get("monitoringTimeline").children;
  assert.equal(timeline.length, 2); assert.equal(timeline[1].children[0].textContent, "Pesaje");
  assert.match(app.nodes.get("lastPosition").textContent, /-34.8/);
  const inspection = app.nodes.get("monitoringCases").children[0];
  assert.ok(inspection.children.some(child => child.textContent === "Detectado"));
  assert.match(inspection.children.at(-1).href, /infracciones\.html\?caseId=501/);
});

test("CU-22: demo shows guide, weighings and case without HTTP; missing APIs never switch mode", async () => {
  const demo = boot({ mode: "demo" }); await settle();
  const row = demo.nodes.get("monitoringRows").children[0];
  await row.children.at(-1).children[0].listeners.click(); await settle();
  assert.equal(demo.requests.length, 0); assert.equal(demo.nodes.get("monitoringCases").children.length, 1);
  assert.ok(demo.nodes.get("monitoringTimeline").children.length >= 2);
  const failed = boot({ respond: () => response({ message: "Service unavailable" }, 503) }); await settle();
  assert.equal(failed.nodes.get("monitoringTable").hidden, true);
  assert.match(failed.nodes.get("monitoringStatus").textContent, /Service unavailable/);
  assert.equal(failed.api.getSession("frontoffice").mode, "api");
});

test("Week 05 pages guard their roles and menus expose only the appropriate entries", async () => {
  for (const [page, role] of [["monitoring", "RESPONSIBLE"], ["nodes", "AUTHORITY"],
    ["fiscalizacion", "RESPONSIBLE"], ["parameters", "AUTHORITY"]]) {
    const app = boot({ page, role }); await settle(); assert.equal(app.requests.length, 0);
  }
  const app = boot(); await settle();
  const officialMenu = app.api.menuItemsForUser({ roles: ["OFFICIAL"] }, "frontoffice");
  assert.ok(officialMenu.some(item => item.page === "funcionario-monitoreo"));
  assert.ok(officialMenu.some(item => item.page === "funcionario-fiscalizacion"));
  assert.ok(!officialMenu.some(item => item.page === "admin-nodos"));
  assert.ok(app.api.menuItemsForUser({ roles: ["ADMINISTRATOR"] }, "backoffice").some(item => item.page === "admin-nodos"));
  assert.ok(app.api.menuItemsForUser({ roles: ["ADMINISTRATOR"] }, "backoffice").some(item => item.page === "admin-inspection-parameters"));
});

test("CU-21: official can sort, group and open a vehicle's inspection cases", async () => {
  const app = boot({ page: "fiscalizacion" }); await settle();
  assert.equal(app.requests[0].path, "/inspection/vehicles");
  assert.equal(app.requests[0].query.get("sort"), "company:asc");
  assert.equal(app.nodes.get("inspectionVehicleRows").children.length, 2);
  const vehicleRow = app.nodes.get("inspectionVehicleRows").children[1];
  assert.match(vehicleRow.children.at(-1).children[0].href, /infracciones\.html\?vehicleId=9/);
  assert.equal(vehicleRow.children[5].children[0].textContent, "Vencida · 15/10/2025");

  app.nodes.get("groupVehiclesByCompany").checked = false;
  app.nodes.get("groupVehiclesByCompany").listeners.change();
  assert.equal(app.nodes.get("inspectionVehicleRows").children.length, 1);
  app.nodes.get("inspectionVehicleHead").listeners.click({
    target: { closest: () => ({ dataset: { sort: "permitEnd" } }) }
  });
  await settle();
  assert.equal(app.requests.at(-1).query.get("sort"), "permitEnd:asc");
});

test("CU-21: demo mode exposes the expired-ITV fixture without HTTP", async () => {
  const app = boot({ page: "fiscalizacion", mode: "demo" }); await settle();
  assert.equal(app.requests.length, 0);
  const vehicleRow = app.nodes.get("inspectionVehicleRows").children[2];
  assert.equal(vehicleRow.children[1].textContent, "FISC 0901");
  assert.match(vehicleRow.children[5].children[0].textContent, /Vencida/);
});

test("CU-18: administrator updates a threshold and sees who changed it in history", async () => {
  const app = boot({ page: "parameters" }); await settle();
  assert.equal(app.requests[0].path, "/admin/inspection-parameters");
  assert.ok(app.requests.every(request => request.authorization === "Bearer backoffice.jwt.token"));
  const firstForm = app.nodes.get("inspectionParameterCards").children[0].children[2];
  const slider = firstForm.children[2];
  slider.value = "1200";
  await firstForm.listeners.submit({ preventDefault() {} }); await settle();
  const update = app.requests.find(request => request.method === "PUT");
  assert.equal(update.path, "/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG");
  assert.deepEqual(update.body, { value: 1200 });
  assert.equal(app.nodes.get("parameterHistoryRows").children.length, 1);
  assert.equal(app.nodes.get("parameterHistoryRows").children[0].children[0].textContent, "admin@example.uy");
});

test("CU-18: demo mode saves a slider change and retains its history without HTTP", async () => {
  const app = boot({ page: "parameters", mode: "demo" }); await settle();
  const form = app.nodes.get("inspectionParameterCards").children[0].children[2];
  form.children[2].value = "900";
  await form.listeners.submit({ preventDefault() {} }); await settle();
  assert.equal(app.requests.length, 0);
  assert.equal(app.nodes.get("inspectionParameterCards").children[0].children[2].children[0].textContent,
    "Valor actual: 900 kg");
  assert.equal(app.nodes.get("parameterHistoryRows").children[0].children[3].textContent, "0 kg");
});

test("N6: demo creates, copies and clears a credential without storing it; rotation returns a different secret", async () => {
  const app = boot({ page: "nodes", mode: "demo" }); await settle();
  app.click("newNode"); app.nodes.get("nodeName").value = "GPS new"; app.nodes.get("nodeType").value = "TRACKING";
  app.nodes.get("nodeActive").checked = true;
  await app.submit("nodeForm"); await settle();
  const firstSecret = app.nodes.get("nodeCredential").value;
  assert.match(firstSecret, /^\d+\.[A-Za-z0-9_-]{43}$/);
  assert.equal(app.nodes.get("credentialDialog").open, true);
  assert.ok([...app.storage.values()].every(value => !value.includes(firstSecret)));
  await app.click("copyCredential"); assert.equal(app.copied[0], firstSecret);
  app.click("closeCredential"); assert.equal(app.nodes.get("nodeCredential").value, "");
  const row = app.nodes.get("nodeRows").children.at(-1);
  row.children.at(-1).children[0].children[2].listeners.click();
  await app.click("confirmRotateNode");
  const nextSecret = app.nodes.get("nodeCredential").value;
  assert.notEqual(nextSecret, firstSecret); assert.match(nextSecret, /^\d+\./);
  app.document.visibilityState = "hidden"; app.documentListeners.visibilitychange();
  assert.equal(app.nodes.get("nodeCredential").value, ""); assert.equal(app.nodes.get("credentialDialog").open, false);
  assert.ok([...app.storage.values()].every(value => !value.includes(nextSecret)));
  assert.equal(app.requests.length, 0);
});

test("N6: API actions use the backoffice JWT and preserve the form on conflict", async () => {
  const app = boot({ page: "nodes", respond: request => request.method === "GET" ? response([node]) : response({ message: "Duplicate node" }, 409) });
  await settle(); app.click("newNode"); app.nodes.get("nodeName").value = "GPS conflict"; app.nodes.get("nodeType").value = "TRACKING";
  await app.submit("nodeForm");
  assert.equal(app.requests.at(-1).authorization, "Bearer backoffice.jwt.token");
  assert.equal(app.requests.at(-1).method, "POST"); assert.equal(app.requests.at(-1).body.name, "GPS conflict");
  assert.equal(app.nodes.get("nodeDialog").open, true); assert.equal(app.nodes.get("nodeName").value, "GPS conflict");
  assert.match(app.nodes.get("nodeFormStatus").textContent, /Duplicate/);
  assert.equal(app.nodes.get("saveNode").disabled, false);
});

test("N6: unavailable node API reports the dependency without switching to demo", async () => {
  const app = boot({ page: "nodes", respond: () => response({ message: "Not found" }, 404) }); await settle();
  assert.match(app.nodes.get("nodesStatus").textContent, /no está disponible/);
  assert.equal(app.api.getSession("backoffice").mode, "api");
  assert.equal(app.nodes.get("nodeRows").children.length, 0);
});

test("N6: node health reflects last authentication and administrative state", async () => {
  const now = Date.now();
  const minutesAgo = minutes => new Date(now - minutes * 60_000).toISOString();
  const examples = [
    { ...node, id: 1, lastSeenAt: minutesAgo(4) },
    { ...node, id: 2, lastSeenAt: minutesAgo(10) },
    { ...node, id: 3, lastSeenAt: minutesAgo(21) },
    { ...node, id: 4, lastSeenAt: null },
    { ...node, id: 5, lastSeenAt: "fecha inválida" },
    { ...node, id: 6, lastSeenAt: new Date(now + 600_000).toISOString() },
    { ...node, id: 7, active: false, lastSeenAt: minutesAgo(1) }
  ];
  const app = boot({ page: "nodes", respond: request => response(request.path === "/admin/nodos" ? examples : []) });
  await settle();
  const badges = app.nodes.get("nodeRows").children.map(row => row.children[3].children[0]);
  assert.deepEqual(badges.map(badge => badge.textContent), ["Reciente", "Demorada", "Sin comunicación reciente", "Desconocida", "Desconocida", "Desconocida", "No evaluada"]);
  assert.deepEqual(badges.map(badge => badge.className.split(" ").at(-1)), ["good", "warning", "critical", "unknown", "unknown", "unknown", "unknown"]);
});

test("N6: trips load without the map and failures are not reported as an empty list", async () => {
  let fail = false;
  const app = boot({ page: "nodes", respond: request => {
    if (request.path === "/admin/nodos") return response([node]);
    if (fail) return response({ message: "Error" }, 503);
    return response([{ tripId: 12, vehicleId: 5, origin: "Origen", destination: "Destino" }]);
  } });
  await settle();
  assert.equal(app.nodes.get("nodesActiveTripsMap").hidden, true);
  assert.equal(app.nodes.get("nodesMapUnavailable").hidden, false);
  assert.equal(app.nodes.get("activeTripsNodesRows").children.length, 1);
  fail = true;
  app.click("refreshNodes"); await settle();
  assert.equal(app.nodes.get("activeTripsNodesTableWrap").hidden, true);
  assert.match(app.nodes.get("activeTripsNodesState").textContent, /No se pudieron cargar/);
});

test("N6: editing and toggling use their dedicated endpoints and preserve last communication", async () => {
  const app = boot({ page: "nodes", respond: request => request.method === "GET" ? response([node]) : response({ ...node, ...request.body }) });
  await settle();
  let actions = app.nodes.get("nodeRows").children[0].children.at(-1).children[0].children;
  actions[0].listeners.click();
  assert.equal(app.nodes.get("nodeName").value, "GPS test");
  app.nodes.get("nodeName").value = "GPS modified";
  await app.submit("nodeForm");
  const update = app.requests.find(request => request.method === "PUT");
  assert.equal(update.path, "/admin/nodos/101"); assert.equal(update.body.name, "GPS modified");
  assert.equal(update.body.vehicleId, 5); assert.equal(update.body.credential, undefined);
  actions = app.nodes.get("nodeRows").children[0].children.at(-1).children[0].children;
  await actions[1].listeners.click();
  const toggle = app.requests.find(request => request.path.endsWith("/estado"));
  assert.deepEqual(toggle.body, { active: false });
});

test("N6: failed rotation allows retry and a credential response in a hidden page is discarded", async () => {
  let attempts = 0;
  const app = boot({ page: "nodes", respond: request => {
    if (request.method === "GET") return response([node]);
    attempts++;
    return attempts === 1 ? response({ message: "Temporary failure" }, 503) : response({ node, credential: "101.one-time-test-secret" });
  } });
  await settle();
  app.nodes.get("nodeRows").children[0].children.at(-1).children[0].children[2].listeners.click();
  await app.click("confirmRotateNode");
  assert.match(app.nodes.get("rotateNodeStatus").textContent, /Temporary failure/);
  assert.equal(app.nodes.get("confirmRotateNode").disabled, false);
  app.document.visibilityState = "hidden";
  await app.click("confirmRotateNode");
  assert.equal(attempts, 2); assert.equal(app.nodes.get("nodeCredential").value, "");
  assert.equal(app.nodes.get("credentialDialog").open, false);
  assert.ok([...app.storage.values()].every(value => !value.includes("one-time-test-secret")));
});

test("CU-22: an older detail response cannot overwrite a newer selection", async () => {
  let finish;
  const app = boot({ respond: request => {
    if (request.path === "/company-applications/companies") return response([trip.company]);
    if (request.path === "/monitoring/trips/31") return new Promise(resolve => { finish = resolve; });
    return response({ items: [trip], total: 1, page: 0, size: 20 });
  } });
  await settle();
  const pending = app.nodes.get("monitoringRows").children[0].children.at(-1).children[0].listeners.click();
  app.click("closeTripDetail");
  finish(response(detail)); await pending;
  assert.equal(app.nodes.get("tripDetail").hidden, true); assert.equal(app.nodes.get("detailContent").hidden, true);
});

test("CU-23b: OFFICIAL menu includes Infracciones and inbox filters/lists/confirms case end-to-end", async () => {
  let caseStatus = "DETECTED";
  let caseResolution = null;
  const caseItem = () => ({
    id: 501,
    caseType: "OVERWEIGHT",
    status: caseStatus,
    description: "Exceso de peso en BAL-R3: medido 50000 kg vs máximo 45000 kg.",
    originatedAt: "2026-11-12T10:00:00-03:00",
    vehicleId: 5,
    licensePlate: "MONITOR 5",
    companyName: "Company B S.A.",
    tripId: 31,
    vehicle: { id: 5, licensePlate: "MONITOR 5", brand: "Scania", model: "R450", maxAllowedWeightKg: 45000, itvValidUntil: "2027-06-30", status: "ACTIVE" },
    company: { id: 2, legalName: "Company B S.A.", commercialName: "Company B", rut: "210000000020" },
    trip: { id: 31, status: "IN_PROGRESS", originAddress: "Origin", destinationAddress: "Destination", cargoType: "Grains", declaredWeightKg: 28000 },
    weighing: { id: 1, scaleCode: "BAL-R3", measuredWeightKg: 50000, weighedAt: "2026-11-12T09:10:00-03:00", source: "SCALE" },
    actions: [
      { id: 1, actionType: "DETECTED", description: "Exceso de peso detectado", createdAt: "2026-11-12T10:00:00-03:00", actorEmail: null }
    ],
    resolution: caseResolution
  });

  const app = boot({
    page: "infracciones",
    respond: request => {
      if (request.path === "/inspection-cases" && request.method === "GET") {
        return response([caseItem()]);
      }
      if (request.path === "/inspection-cases/501" && request.method === "GET") {
        return response(caseItem());
      }
      if (request.path === "/inspection-cases/501/confirm" && request.method === "POST") {
        caseStatus = "CONFIRMED";
        caseResolution = {
          id: 90,
          decision: "CONFIRMED",
          reason: request.body.reason,
          resolvedAt: "2026-11-12T11:00:00-03:00",
          resolvedById: 1,
          resolvedByEmail: "funcionario@demo.carga.uy",
          resolvedByName: "funcionario@demo.carga.uy"
        };
        return response(caseItem());
      }
      return response({ message: "Not found" }, 404);
    }
  });
  await settle();

  const menu = app.api.menuItemsForUser({ roles: ["OFFICIAL"] }, "frontoffice");
  assert.ok(menu.some(item => item.page === "funcionario-infracciones" && item.href.endsWith("/frontoffice/funcionarios/infracciones.html")));

  assert.equal(app.nodes.get("caseRows").children.length, 1);
  assert.equal(app.nodes.get("caseRows").children[0].children[6].children[0].textContent, "Detectado");

  // Filter by status and caseType
  app.nodes.get("statusFilter").value = "DETECTED";
  app.nodes.get("caseTypeFilter").value = "OVERWEIGHT";
  app.submit("infraccionesFilterForm");
  await settle();
  const filterRequest = app.requests.findLast(req => req.path === "/inspection-cases");
  assert.equal(filterRequest.query.get("status"), "DETECTED");
  assert.equal(filterRequest.query.get("caseType"), "OVERWEIGHT");
  assert.equal(filterRequest.authorization, "Bearer frontoffice.jwt.token");

  // Open detail
  await app.nodes.get("caseRows").children[0].children[7].children[0].listeners.click();
  assert.equal(app.nodes.get("caseDetailPanel").hidden, false);
  assert.equal(app.nodes.get("resolveCaseForm").hidden, false);
  assert.equal(app.nodes.get("caseResolutionBox").hidden, true);
  assert.ok(app.nodes.get("caseEvidenceGrid").children.some(group => group.children.some(node => node.textContent.includes("50000 kg"))));
  assert.ok(app.nodes.get("caseSummaryGrid").children.some(group => group.children[1].textContent.includes("En curso")));
  assert.ok(app.nodes.get("caseEvidenceGrid").children.some(group => group.children[1].textContent.includes("Balanza")));

  // Type reason and confirm infraction
  app.nodes.get("resolutionReasonInput").value = "Ticket de balanza verificado.";
  app.nodes.get("resolutionReasonInput").listeners.input();
  assert.equal(app.nodes.get("reasonCharCount").textContent, "29 / 1000 caracteres");

  await app.click("confirmCaseButton");
  const confirmReq = app.requests.find(req => req.path === "/inspection-cases/501/confirm");
  assert.equal(confirmReq.method, "POST");
  assert.deepEqual(confirmReq.body, { reason: "Ticket de balanza verificado." });

  assert.equal(app.nodes.get("resolveCaseForm").hidden, true);
  assert.equal(app.nodes.get("caseResolutionBox").hidden, false);
  assert.match(app.nodes.get("caseDetailStatus").textContent, /confirmada correctamente/);

  // Return to inbox and see the case resolved in the list
  app.click("backToInboxButton");
  assert.equal(app.nodes.get("caseDetailPanel").hidden, true);
  assert.equal(app.nodes.get("caseRows").children[0].children[6].children[0].textContent, "Confirmado");
  assert.equal(app.nodes.get("caseRows").children[0].children[7].children[0].textContent, "Ver resolución");
});

test("CU-23b: demo mode supports deep link (?caseId=501), dismissal, and 409 conflict on already resolved case", async () => {
  const app = boot({ page: "infracciones", mode: "demo", search: "?caseId=501" });
  await settle();
  await settle();

  assert.equal(app.requests.length, 0);
  assert.equal(app.nodes.get("caseDetailPanel").hidden, false);
  assert.match(app.nodes.get("caseDetailTitle").textContent, /#501/);

  app.nodes.get("resolutionReasonInput").value = "Permiso especial verificado en ruta.";
  await app.click("dismissCaseButton");
  assert.equal(app.nodes.get("caseResolutionBox").hidden, false);
  assert.equal(app.nodes.get("resolveCaseForm").hidden, true);

  // Attempting a direct API call again in demo mode returns 409 CASE_ALREADY_RESOLVED
  await assert.rejects(
    () => app.api.apiFetch("/inspection-cases/501/confirm", {
      method: "POST",
      body: JSON.stringify({ reason: "Intento duplicado" }),
      scope: "frontoffice",
      requiredRole: "OFFICIAL"
    }),
    err => err.status === 409 && err.code === "CASE_ALREADY_RESOLVED"
  );
});


test("Descargo: responsable consulta su caso y presenta el texto una sola vez", async () => {
  let submitted = false;
  const caseData = () => ({ id: 19, licensePlate: "AAA1234", caseType: "OVERWEIGHT", status: "IN_RESPONSE_PERIOD", evidence: "Lectura de balanza", deadlineAt: "2099-01-01T12:00:00Z", defenseContent: submitted ? "La carga era distinta" : null, defenseSubmittedAt: submitted ? "2026-11-17T12:00:00Z" : null });
  const app = boot({ page: "mis-infracciones", role: "RESPONSIBLE", respond: request => {
    if (request.path === "/inspection-cases") return response([caseData()]);
    if (request.path === "/inspection-cases/19" && request.method === "GET") return response(caseData());
    if (request.path === "/inspection-cases/19/defense" && request.method === "POST") { submitted = true; return response(caseData()); }
    return response({}, 404);
  }});
  await settle();
  assert.ok(app.api.menuItemsForUser({roles: ["RESPONSIBLE"]}, "frontoffice").some(x => x.page === "mis-infracciones"));
  await app.nodes.get("caseRows").children[0].children[5].children[0].listeners.click();
  assert.equal(app.nodes.get("defenseForm").hidden, false);
  app.nodes.get("defenseContent").value = "La carga era distinta";
  await app.submit("defenseForm");
  const request = app.requests.find(x => x.path.endsWith("/defense"));
  assert.equal(request.authorization, "Bearer frontoffice.jwt.token");
  assert.equal(request.body.content, "La carga era distinta");
  assert.equal(app.nodes.get("defenseForm").hidden, true);
  assert.match(app.nodes.get("pageStatus").textContent, /presentado correctamente/);
});
