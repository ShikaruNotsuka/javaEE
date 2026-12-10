const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

// Runs the shipped HTML and scripts with a small DOM, not a simulated implementation of the form.
// This does not check browser rendering. The opt-in final test uses the real local APIs.
const webRoot = path.resolve(__dirname, "../../carga-web/src/main/webapp");
const html = fs.readFileSync(path.join(webRoot, "nueva-guia.html"), "utf8");
const settle = () => new Promise(resolve => setImmediate(resolve));
const vehicle = { id: 47, plate: "SAB 0047", brand: "Scania", model: "R450", capacity: 30,
  permitStartOn: "2020-01-01", permitExpiresOn: "2099-12-31", itvExpiresOn: "2099-12-31" };
const driver = { id: 83, name: "chofer@example.invalid" };
const response = (data, status = 200) => ({ status, ok: status >= 200 && status < 300, json: async () => data });

function boot({ mode = "api", authToken = "test.jwt.signature", respond } = {}) {
  const nodes = new Map();
  for (const match of html.matchAll(/<([a-z][a-z0-9]*)\b([^>]*)>/gi)) {
    const [, tag, attrs] = match;
    const id = attrs.match(/\bid="([^"]+)"/)?.[1];
    if (!id) continue;
    const node = { tag, value: "", textContent: "", disabled: /\bdisabled\b/.test(attrs),
      required: /\brequired\b/.test(attrs), type: attrs.match(/\btype="([^"]+)"/)?.[1],
      children: [], listeners: {}, validationMessage: "", className: "",
      setAttribute() {}, setCustomValidity(message) { this.validationMessage = message; },
      addEventListener(type, callback) { this.listeners[type] = callback; },
      append(child) { this.children.push(child); }, replaceChildren(...children) { this.children = children; }
    };
    Object.defineProperty(node, "selectedOptions", { get() { return this.children.filter(child => child.value === this.value); } });
    nodes.set(id, node);
  }
  const fields = [...nodes.values()].filter(node => ["input", "select"].includes(node.tag));
  const form = nodes.get("tripForm");
  form.elements = { namedItem: name => nodes.get(name) };
  form.querySelectorAll = () => fields;
  form.reportValidity = () => fields.every(field => field.disabled || (!field.validationMessage && (!field.required || field.value)));
  const storage = new Map();
  const sessionKey = "carga.uy:/carga-uy/:session";
  storage.set(sessionKey, JSON.stringify({ token: authToken, mode,
    user: { id: 1, roles: ["RESPONSIBLE"], companyId: 2 } }));
  const requests = [];
  const redirects = [];
  const document = { querySelector: selector => nodes.get(selector.slice(1)), currentScript: null,
    createElement: tag => ({ tag, value: "", textContent: "" }) };
  const window = { location: { replace: url => redirects.push(url) } };
  const sandbox = { document, window, URL, Headers, structuredClone, FormData: class {},
    sessionStorage: { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) },
    async fetch(url, options) {
      const request = { path: new URL(url).pathname, method: options.method || "GET",
        authorization: options.headers.get("Authorization"), body: options.body && JSON.parse(options.body) };
      requests.push(request);
      if (respond) return respond(request);
      if (request.path.endsWith("/vehiculos")) return response([vehicle]);
      if (request.path.endsWith("/choferes")) return response([driver]);
      return response({ id: 101, status: "ASSIGNED" }, 201);
    }
  };
  vm.createContext(sandbox);
  for (const name of ["demo.js", "api.js", "nueva-guia.js"]) {
    document.currentScript = { src: `https://example.invalid/carga-uy/assets/js/${name}` };
    vm.runInContext(fs.readFileSync(path.join(webRoot, "assets/js", name), "utf8"), sandbox, { filename: name });
  }
  return { nodes, requests, redirects, storage, api: window.CargaApi,
    submit: () => form.listeners.submit({ preventDefault() {} }),
    async fill(values = {}) {
      await settle();
      const tomorrow = new Date(Date.now() + 86400000).toISOString().slice(0, 10);
      const data = { origin: " Montevideo ", destination: "Durazno", clientIndustry: "Forestal", cargoVolume: "20",
        guideAt: `${tomorrow}T08:30`, vehicleId: String(vehicle.id), driverId: String(driver.id), ...values };
      for (const [name, value] of Object.entries(data)) nodes.get(name).value = value;
      form.listeners.input();
    }
  };
}

test("Selectors use company API IDs; creating sends the B3 DTO with Bearer, once", async () => {
  const app = boot();
  assert.equal(app.nodes.get("createTripButton").disabled, true);
  await app.fill();
  assert.deepEqual(app.requests.map(r => r.path), ["/carga-uy/api/empresa/vehiculos", "/carga-uy/api/empresa/choferes"]);
  assert.match(app.nodes.get("previewVehicle").textContent, /SAB 0047/);
  assert.match(app.nodes.get("previewDriver").textContent, /chofer@example/);
  await app.submit();
  const request = app.requests.at(-1);
  assert.equal(request.path, "/carga-uy/api/empresa/viajes");
  assert.equal(request.method, "POST");
  assert.equal(request.authorization, "Bearer test.jwt.signature");
  assert.deepEqual(request.body, { origin: "Montevideo", destination: "Durazno", clientIndustry: "Forestal", cargoVolume: 20,
    guideAt: app.nodes.get("guideAt").value, vehicleId: 47, driverId: 83 });
  assert.match(app.nodes.get("tripStatus").textContent, /#101 creado y asignado/);
  await app.submit();
  assert.equal(app.requests.filter(r => r.method === "POST").length, 1);
});

test("Volume above capacity, expired documents, past dates and unknown selectors do not submit", async () => {
  for (const [values, field] of [
    [{ cargoVolume: "31" }, "cargoVolume"], [{ guideAt: "2000-01-01T08:00" }, "guideAt"],
    [{ guideAt: "9999-01-01T08:00" }, "vehicleId"], [{ vehicleId: "999" }, "vehicleId"],
    [{ driverId: "999" }, "driverId"], [{ origin: "   " }, "origin"]
  ]) {
    const app = boot();
    await app.fill(values);
    await app.submit();
    assert.equal(app.requests.some(r => r.method === "POST"), false);
    assert.ok(app.nodes.get(field).validationMessage, `${field}: expected a validation message`);
  }
});

test("No company drivers keeps creation disabled", async () => {
  const app = boot({ respond: request => response(request.path.endsWith("/vehiculos") ? [vehicle] : []) });
  await app.fill();
  assert.equal(app.nodes.get("createTripButton").disabled, true);
  assert.match(app.nodes.get("optionsStatus").textContent, /al menos un vehículo y un chofer/);
  await app.submit();
  assert.equal(app.requests.some(r => r.method === "POST"), false);
});

test("An unavailable API shows its error; no automatic switch to demo", async () => {
  const app = boot({ respond: () => response({ message: "Servicio pendiente" }, 404) });
  await app.fill();
  assert.equal(app.nodes.get("createTripButton").disabled, true);
  assert.match(app.nodes.get("optionsStatus").textContent, /Servicio pendiente/);
  assert.equal(app.api.getSession().mode, "api");
});

test("Conflict on create preserves input and allows correction", async () => {
  const app = boot({ respond: request => request.method === "POST" ? response({ message: "Chofer ocupado" }, 409)
    : response(request.path.endsWith("/vehiculos") ? [vehicle] : [driver]) });
  await app.fill();
  await app.submit();
  assert.match(app.nodes.get("tripStatus").textContent, /Chofer ocupado/);
  assert.equal(app.nodes.get("destination").value, "Durazno");
  assert.equal(app.nodes.get("createTripButton").disabled, false);
});

test("Expired Bearer while loading clears the session and redirects to login", async () => {
  const app = boot({ respond: () => response({}, 401) });
  await settle();
  assert.equal(app.api.getSession(), null);
  assert.ok(app.redirects.some(url => new URL(url).searchParams.get("reason") === "expired"));
  assert.equal(app.nodes.get("createTripButton").disabled, true);
});

test("Demo creation persists a new assigned trip without HTTP", async () => {
  const app = boot({ mode: "demo" });
  await app.fill({ vehicleId: "3", driverId: "13" });
  await app.submit();
  const trips = await app.api.apiFetch("/empresa/viajes");
  assert.equal(app.requests.length, 0);
  assert.equal(trips[0].guide.destination, "Durazno");
  assert.equal(trips[0].status, "ASSIGNED");
  assert.equal(trips[0].driver.id, 13);
  assert.equal(trips[0].vehicle.id, 3);
  assert.match(app.nodes.get("tripStatus").textContent, /creado y asignado/);
});

test("Local WildFly: vehicle CRUD, form creates a trip visible to the driver, events update the company list",
  { skip: !process.env.CARGA_LIVE_URL, timeout: 30000 }, async () => {
    // Explicitly opt in: this changes demo data and only accepts a loopback server.
    const base = new URL(process.env.CARGA_LIVE_URL);
    assert.ok(["127.0.0.1", "localhost", "[::1]"].includes(base.hostname), "Only a local Docker server is allowed");
    async function call(route, method = "GET", body, token) {
      const result = await fetch(`${base.origin}/carga-uy/api${route}`, { method,
        headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
        body: body === undefined ? undefined : JSON.stringify(body) });
      const data = await result.json().catch(() => null);
      assert.ok(result.ok, `${method} ${route}: HTTP ${result.status} ${data?.message || ""}`);
      return data;
    }
    const responsible = await call("/auth/login", "POST", { email: "responsable@demo.carga.uy", password: "Demo1234" });
    const chauffeur = await call("/auth/login", "POST", { email: "chofer@demo.carga.uy", password: "Demo1234" });
    assert.ok(responsible.user.roles.includes("RESPONSIBLE"));
    assert.ok(chauffeur.user.roles.includes("DRIVER"));

    const payload = { plate: `LUC${Date.now()}`, brand: "Scania", model: "R450", weight: 9500, capacity: 30,
      permit: "S2-LOCAL", permitStartOn: "2020-01-01", permitExpiresOn: "2099-12-31", itvExpiresOn: "2099-12-31" };
    const vehicle = await call("/empresa/vehiculos", "POST", payload, responsible.token);
    await call(`/empresa/vehiculos/${vehicle.id}`, "PUT", { ...payload, model: "R500" }, responsible.token);
    let fleet = await call("/empresa/vehiculos", "GET", undefined, responsible.token);
    assert.equal(fleet.find(entry => entry.id === vehicle.id).model, "R500");
    await call(`/empresa/vehiculos/${vehicle.id}`, "DELETE", undefined, responsible.token);
    fleet = await call("/empresa/vehiculos", "GET", undefined, responsible.token);
    assert.equal(fleet.some(entry => entry.id === vehicle.id), false);
    const assignedVehicle = await call("/empresa/vehiculos", "POST", payload, responsible.token);

    async function event(tripId, type) {
      const result = await call("/chofer/eventos", "POST", { events: [{ id: require("node:crypto").randomUUID(), tripId,
        type, eventAt: new Date().toISOString(), volume: null, description: null }] }, chauffeur.token);
      assert.equal(result.results[0].result, "CREATED");
    }
    // Finish the previous local demo assignment so the driver can receive the new one.
    const previous = await call("/chofer/viaje-asignado", "GET", undefined, chauffeur.token);
    if (previous) {
      if (previous.status === "ASSIGNED") await event(previous.tripId, "TRIP_START");
      if (previous.status !== "FINISHED") await event(previous.tripId, "TRIP_END");
    }

    const app = boot({ authToken: responsible.token, respond: request => fetch(`${base.origin}${request.path}`, {
      method: request.method, headers: { "Content-Type": "application/json", Authorization: request.authorization },
      body: request.body === undefined ? undefined : JSON.stringify(request.body)
    }) });
    for (let tries = 0; app.nodes.get("retryOptionsButton").disabled && tries < 200; tries++) {
      await new Promise(resolve => setTimeout(resolve, 25));
    }
    assert.equal(app.nodes.get("createTripButton").disabled, false, app.nodes.get("optionsStatus").textContent);
    await app.fill({ vehicleId: String(assignedVehicle.id), driverId: String(chauffeur.user.id) });
    await app.submit();
    assert.match(app.nodes.get("tripStatus").textContent, /creado y asignado/);
    const assigned = await call("/chofer/viaje-asignado", "GET", undefined, chauffeur.token);
    assert.equal(assigned.vehicle.licensePlate, payload.plate);
    assert.equal(assigned.destination, "Durazno");
    assert.equal(assigned.status, "ASSIGNED");
    await event(assigned.tripId, "TRIP_START");
    const trips = await call("/empresa/viajes", "GET", undefined, responsible.token);
    assert.equal(trips.find(trip => trip.id === assigned.tripId).status, "IN_PROGRESS");
  });
