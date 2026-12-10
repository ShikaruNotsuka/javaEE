const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

// Contract tests for the real scripts, using the real login HTML and a small DOM stub.
// HTTP responses are controlled; these tests do not start WildFly or a browser.
const webRoot = path.resolve(__dirname, "../../carga-web/src/main/webapp");
const html = fs.readFileSync(path.join(webRoot, "index.html"), "utf8");
const user = { id: 15, email: "responsable@example.invalid", roles: ["RESPONSIBLE"], companyId: 3 };
const token = "test.jwt.signature";
const savedSession = { token, user, mode: "api" };
const credentials = { email: " responsable@example.invalid ", password: "test-password", nationalId: "45678901" };
const settle = () => new Promise(resolve => setImmediate(resolve));
const response = (data, status = 200) => ({ status, ok: status >= 200 && status < 300, json: async () => data });

function boot({ contextPath = "/carga-uy/", session, search = "", respond } = {}) {
  const sessionKey = `carga.uy:${contextPath}:session`;
  const storage = new Map();
  if (session !== undefined) {
    storage.set(sessionKey, typeof session === "string" ? session : JSON.stringify(session));
  }
  const requests = [];
  const redirects = [];
  function element(id, tag) {
    return {
      id, tag, hidden: false, disabled: false, value: "", textContent: "", className: "", dataset: {}, listeners: {},
      classList: { toggle() {} }, setAttribute() {}, focus() {}, reset() {}, reportValidity() { return true; },
      addEventListener(type, callback) { this.listeners[type] = callback; }
    };
  }
  const elements = new Map();
  const buttons = [];
  const tabs = [];
  for (const match of html.matchAll(/<([a-z][a-z0-9]*)\b([^>]*)>/gi)) {
    const [, tag, attributes] = match;
    const id = attributes.match(/\bid="([^"]+)"/)?.[1];
    const node = element(id, tag);
    if (id) elements.set(id, node);
    if (tag === "button") buttons.push(node);
    const tab = attributes.match(/\bdata-tab="([^"]+)"/)?.[1];
    if (tab) { node.dataset.tab = tab; tabs.push(node); }
  }
  const document = {
    currentScript: null,
    querySelector(selector) { return elements.get(selector.slice(1)) || null; },
    querySelectorAll(selector) {
      if (selector === "[data-tab]") return tabs;
      if (selector === "button") return buttons;
      throw new Error(`Unexpected selector: ${selector}`);
    }
  };
  const window = { location: { search, replace(url) { redirects.push(url); } } };
  const sandbox = {
    document, window, URL, URLSearchParams, Headers, structuredClone,
    sessionStorage: {
      getItem(key) { return storage.get(key) ?? null; },
      setItem(key, value) { storage.set(key, String(value)); },
      removeItem(key) { storage.delete(key); }
    },
    FormData: class { get(name) { return credentials[name]; } },
    async fetch(url, options) {
      const request = { path: new URL(url).pathname, method: options.method || "GET",
        authorization: options.headers.get("Authorization"), body: options.body && JSON.parse(options.body) };
      requests.push(request);
      if (respond) return respond(request);
      if (request.path.endsWith("/auth/me")) return response(user);
      if (request.path.endsWith("/auth/login")) return response({ authenticated: true, token, user, expiresIn: 43200 });
      if (request.path.endsWith("/auth/signup")) return response({ authenticated: true, token, user: { ...user, roles: [] } }, 201);
      return response([]);
    }
  };
  vm.createContext(sandbox);
  for (const name of ["demo.js", "api.js", "auth.js"]) {
    document.currentScript = { src: `https://example.invalid${contextPath}assets/js/${name}` };
    vm.runInContext(fs.readFileSync(path.join(webRoot, "assets/js", name), "utf8"), sandbox, { filename: name });
  }
  return {
    requests, redirects, buttons, storage, sessionKey, elements, api: window.CargaApi,
    submit: id => elements.get(id).listeners.submit({ preventDefault() {} }),
    click: id => elements.get(id).listeners.click()
  };
}

test("Las fechas se muestran en hora de Uruguay sin alterar las fechas de calendario", () => {
  const { api } = boot();
  assert.equal(api.formatDateTime(1796581524.010133), "06/12/2026, 15:25:24");
  assert.equal(api.formatDateTime("1796581524010"), "06/12/2026, 15:25:24");
  assert.equal(api.formatDateTime("2026-12-06T15:25:24"), "06/12/2026, 15:25:24");
  assert.equal(api.formatDateTime("2026-12-06T18:25:24Z"), "06/12/2026, 15:25:24");
  assert.equal(api.formatDateTime(null), "Sin fecha");
  assert.equal(api.formatDateTime("fecha inválida"), "Sin fecha");
  assert.equal(api.formatCalendarDate("2026-01-01"), "01/01/2026");
  assert.equal(api.formatCalendarDate("2026-02-30"), "Sin fecha");
});

for (const contextPath of ["/", "/carga-uy/"]) {
  test(`JWT login and Bearer requests in ${contextPath}`, async () => {
    const app = boot({ contextPath });
    await app.submit("loginPanel");
    assert.deepEqual(app.requests[0], { path: `${contextPath}api/auth/login`, method: "POST", authorization: null,
      body: { email: user.email, password: credentials.password } });
    assert.equal(JSON.parse(app.storage.get(app.sessionKey)).token, token);
    assert.equal(new URL(app.redirects[0]).pathname, `${contextPath}vehiculos.html`);
    await app.api.apiFetch("/empresa/vehiculos");
    assert.equal(app.requests[1].authorization, `Bearer ${token}`);
  });

  test(`Stored JWT is checked with /auth/me before entering in ${contextPath}`, async () => {
    const app = boot({ contextPath, session: savedSession });
    assert.equal(app.redirects.length, 0);
    await settle();
    assert.deepEqual(app.requests.map(r => [r.path, r.authorization]), [[`${contextPath}api/auth/me`, `Bearer ${token}`]]);
    assert.equal(new URL(app.redirects[0]).pathname, `${contextPath}vehiculos.html`);
  });

  test(`Demo login and restore do not use HTTP in ${contextPath}`, async () => {
    const app = boot({ contextPath });
    app.click("demoButton");
    assert.equal(app.api.getSession().mode, "demo");
    const vehicles = await app.api.apiFetch("/empresa/vehiculos");
    assert.ok(vehicles.length > 0);
    assert.equal(app.requests.length, 0);
    const restored = boot({ contextPath, session: app.api.getSession() });
    await settle();
    assert.equal(restored.requests.length, 0);
    assert.equal(new URL(restored.redirects[0]).pathname, `${contextPath}vehiculos.html`);
  });
}

test("No saved session does not call a legacy session endpoint", async () => {
  const app = boot();
  await settle();
  assert.equal(app.requests.length, 0);
  assert.equal(app.redirects.length, 0);
});

test("Expired JWT is discarded and requests login again", async () => {
  const app = boot({ session: savedSession, respond: () => response({ message: "Token vencido" }, 401) });
  await settle();
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.equal(new URL(app.redirects[0]).searchParams.get("reason"), "expired");
  assert.ok(app.buttons.every(button => !button.disabled));
});

test("/auth/me user with only DRIVER role is rejected on frontoffice", async () => {
  const app = boot({ session: savedSession, respond: () => response({ ...user, roles: ["DRIVER"] }) });
  await settle();
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.equal(app.redirects.length, 0);
  assert.match(app.elements.get("statusMessage").textContent, /responsable de empresa/);
});

test("Failed login shows an error without an expiration redirect", async () => {
  const app = boot({ respond: () => response({ message: "Credenciales incorrectas" }, 401) });
  await app.submit("loginPanel");
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.equal(app.redirects.length, 0);
  assert.equal(app.elements.get("statusMessage").textContent, "Credenciales incorrectas");
});

test("A login response without a token cannot open the panel", async () => {
  const app = boot({ respond: () => response({ authenticated: true, user }) });
  await app.submit("loginPanel");
  assert.equal(app.redirects.length, 0);
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.match(app.elements.get("statusMessage").textContent, /token/);
});

test("Signup keeps the current request contract without granting a company role", async () => {
  const app = boot();
  await app.submit("signupPanel");
  assert.deepEqual(app.requests[0].body, { nationalId: credentials.nationalId, email: user.email, password: credentials.password });
  assert.equal(app.requests[0].path, "/carga-uy/api/auth/signup");
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.equal(app.redirects.length, 0);
  assert.equal(app.elements.get("loginPanel").hidden, false);
});

test("Explicit logout discards a saved session without trying to restore it", async () => {
  const app = boot({ session: savedSession, search: "?reason=logout" });
  await settle();
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.equal(app.requests.length, 0);
  assert.equal(app.redirects.length, 0);
});

test("Network failure during restoration leaves login available", async () => {
  const app = boot({ session: savedSession, respond: () => { throw new TypeError("Failed to fetch"); } });
  await settle();
  assert.equal(app.redirects.length, 0);
  assert.equal(app.storage.has(app.sessionKey), false);
  assert.ok(app.buttons.every(button => !button.disabled));
  assert.match(app.elements.get("statusMessage").textContent, /conectar/);
});

test("gub.uy starts the backend flow with client=web and clears any demo session", () => {
  const app = boot();
  app.click("demoButton");
  app.click("gubuyButton");
  assert.equal(app.storage.has(app.sessionKey), false);
  const target = new URL(app.redirects.at(-1));
  assert.equal(target.pathname, "/carga-uy/api/auth/gubuy/login");
  assert.equal(target.search, "?client=web");
  assert.equal(app.requests.length, 0);
});

test("A first login without functional role redirects to Registrar mi empresa (W12)", async () => {
  const app = boot({ respond: () => response({ token, user: { ...user, roles: [] } }) });
  await app.submit("loginPanel");
  assert.equal(app.storage.has(app.sessionKey), true);
  assert.equal(new URL(app.redirects[0]).pathname, "/carga-uy/frontoffice/ciudadanos/mi-empresa.html");
});

test("A login with OFFICIAL role redirects to Bandeja de empresas (W12)", async () => {
  const app = boot({ respond: () => response({ token, user: { ...user, roles: ["OFFICIAL"] } }) });
  await app.submit("loginPanel");
  assert.equal(app.storage.has(app.sessionKey), true);
  assert.equal(new URL(app.redirects[0]).pathname, "/carga-uy/frontoffice/funcionarios/index.html");
});
