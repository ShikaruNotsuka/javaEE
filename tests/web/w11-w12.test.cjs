const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const webRoot = path.resolve(__dirname, "../../carga-web/src/main/webapp");
const backofficeHtml = fs.readFileSync(path.join(webRoot, "backoffice/index.html"), "utf8");
const settle = () => new Promise(resolve => setImmediate(resolve));
const response = (data, status = 200) => ({ status, ok: status >= 200 && status < 300, json: async () => data });

function bootBackoffice({ contextPath = "/carga-uy/", storage = new Map(), search = "", credentials = { email: "admin@demo.carga.uy", password: "Demo1234" }, respond } = {}) {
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
  for (const match of backofficeHtml.matchAll(/<([a-z][a-z0-9]*)\b([^>]*)>/gi)) {
    const [, tag, attributes] = match;
    const id = attributes.match(/\bid="([^"]+)"/)?.[1];
    const node = element(id, tag);
    if (id) elements.set(id, node);
    if (tag === "button") buttons.push(node);
  }
  const document = {
    currentScript: null,
    body: { dataset: { scope: "backoffice" } },
    querySelector(selector) { return elements.get(selector.slice(1)) || null; },
    querySelectorAll(selector) {
      if (selector === "button") return buttons;
      return [];
    }
  };
  const window = { location: { pathname: `${contextPath}backoffice/index.html`, search, replace(url) { redirects.push(url); } } };
  const adminUser = { id: 40, email: "admin@demo.carga.uy", roles: ["ADMINISTRATOR"], companyId: null };
  const token = "backoffice.jwt.token";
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
      if (request.path.endsWith("/auth/me")) return response(adminUser);
      if (request.path.endsWith("/auth/login")) return response({ authenticated: true, token, user: adminUser, expiresIn: 43200 });
      return response([]);
    }
  };
  vm.createContext(sandbox);
  for (const name of ["demo.js", "api.js", "backoffice-auth.js"]) {
    document.currentScript = { src: `https://example.invalid${contextPath}assets/js/${name}` };
    vm.runInContext(fs.readFileSync(path.join(webRoot, "assets/js", name), "utf8"), sandbox, { filename: name });
  }
  return {
    requests, redirects, storage, elements, api: window.CargaApi, demo: window.CargaDemo,
    submit: () => elements.get("backofficeLoginForm").listeners.submit({ preventDefault() {} }),
    click: id => elements.get(id).listeners.click()
  };
}

test("W12: Backoffice login redirects ADMINISTRATOR to backoffice/administradores/index.html", async () => {
  const app = bootBackoffice();
  await app.submit();
  assert.equal(app.requests[0].path, "/carga-uy/api/auth/login");
  assert.equal(new URL(app.redirects[0]).pathname, "/carga-uy/backoffice/administradores/index.html");
  assert.equal(app.storage.has("carga.uy:/carga-uy/:backoffice-session"), true);
  assert.equal(app.storage.has("carga.uy:/carga-uy/:session"), false);
});

test("W12: Backoffice login redirects AUTHORITY to backoffice/autoridades/index.html and can call authority endpoints", async () => {
  const authority = { id: 41, email: "autoridad@demo.carga.uy", roles: ["AUTHORITY"] };
  const app = bootBackoffice({
    respond: request => {
      if (request.path.endsWith("/auth/login")) {
        return response({
          authenticated: true,
          token: "auth.jwt.token",
          user: authority
        });
      }
      return response({});
    }
  });
  await app.submit();
  assert.equal(new URL(app.redirects[0]).pathname, "/carga-uy/backoffice/autoridades/index.html");
  await app.api.apiFetch("/authority/dashboard", { requiredRole: "AUTHORITY" });
  assert.equal(app.requests[1].path, "/carga-uy/api/authority/dashboard");
  assert.equal(app.requests[1].authorization, "Bearer auth.jwt.token");
});

test("W12: Backoffice login rejects frontoffice-only RESPONSIBLE role", async () => {
  const app = bootBackoffice({
    respond: () => response({
      authenticated: true,
      token: "resp.jwt.token",
      user: { id: 15, email: "responsable@demo.carga.uy", roles: ["RESPONSIBLE"], companyId: 3 }
    })
  });
  await app.submit();
  assert.equal(app.redirects.length, 0);
  assert.equal(app.storage.has("carga.uy:/carga-uy/:backoffice-session"), false);
  assert.match(app.elements.get("statusMessage").textContent, /administrador o autoridad/);
});

test("W12: Frontoffice and Backoffice sessions are isolated in sessionStorage", async () => {
  const sharedStorage = new Map();
  sharedStorage.set("carga.uy:/carga-uy/:session", JSON.stringify({
    token: "frontoffice.jwt",
    mode: "api",
    user: { id: 15, email: "responsable@demo.carga.uy", roles: ["RESPONSIBLE"], companyId: 3 }
  }));
  const bo = bootBackoffice({ storage: sharedStorage, search: "?reason=logout" });
  await settle();
  // Logging out of backoffice must not remove frontoffice session
  assert.equal(sharedStorage.has("carga.uy:/carga-uy/:session"), true);
  assert.equal(sharedStorage.has("carga.uy:/carga-uy/:backoffice-session"), false);
  await bo.submit();
  assert.equal(bo.api.getSession("frontoffice").token, "frontoffice.jwt");
  assert.equal(bo.api.getSession("backoffice").token, "backoffice.jwt.token");
});

test("W11: Demo driver management supports list, link by nationalId, conflict checks, and unlink", async () => {
  const app = bootBackoffice();
  const demoSession = app.demo.start("RESPONSIBLE");
  app.api.saveSession(demoSession, "demo", "frontoffice");

  const initialDrivers = await app.api.apiFetch("/empresa/choferes", { scope: "frontoffice" });
  assert.equal(initialDrivers.length, 3);

  // Link available citizen by cédula (45556667)
  const linked = await app.api.apiFetch("/empresa/choferes", {
    method: "POST",
    body: JSON.stringify({ document: "45556667" }),
    scope: "frontoffice"
  });
  assert.equal(linked.nationalId, "45556667");

  // Duplicate link returns 409 DRIVER_ALREADY_ASSIGNED
  await assert.rejects(
    () => app.api.apiFetch("/empresa/choferes", {
      method: "POST",
      body: JSON.stringify({ document: "45556667" }),
      scope: "frontoffice"
    }),
    err => err.status === 409 && err.code === "DRIVER_ALREADY_ASSIGNED"
  );

  // Driver in another company (49998887) returns 409 DRIVER_ALREADY_ASSIGNED
  await assert.rejects(
    () => app.api.apiFetch("/empresa/choferes", {
      method: "POST",
      body: JSON.stringify({ document: "49998887" }),
      scope: "frontoffice"
    }),
    err => err.status === 409 && err.code === "DRIVER_ALREADY_ASSIGNED"
  );

  // Driver with active trip (id 12) cannot be unlinked
  await assert.rejects(
    () => app.api.apiFetch("/empresa/choferes/12", { method: "DELETE", scope: "frontoffice" }),
    err => err.status === 409 && err.code === "DRIVER_HAS_ACTIVE_TRIPS"
  );

  // Unlink newly linked driver succeeds
  await app.api.apiFetch(`/empresa/choferes/${linked.id}`, { method: "DELETE", scope: "frontoffice" });
  const afterUnlink = await app.api.apiFetch("/empresa/choferes", { scope: "frontoffice" });
  assert.equal(afterUnlink.length, 3);
});
