const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const webRoot = path.resolve(__dirname, "../../carga-web/src/main/webapp");
const script = fs.readFileSync(path.join(webRoot, "assets/js/publico.js"), "utf8");
const settle = () => new Promise(resolve => setImmediate(resolve));
const response = (data, status = 200) => ({ ok: status >= 200 && status < 300, status, json: async () => data });
const statistics = () => ({
  year: 2026, snapshotDate: "2026-11-06", minimumCompanyCount: 5,
  enabledCompanies: { count: 8, suppressed: false },
  enabledVehicles: { count: null, suppressed: true },
  completedTrips: [{ period: "2026-01", count: null, suppressed: true }, { period: "2026-02", count: 31, suppressed: false }]
});

function boot({ page = "permisos.html", contextPath = "/carga-uy/", respond = () => response({ enabled: true, permitsStatus: "VALID" }) } = {}) {
  const nodes = new Map();
  const requests = [];
  function element() {
    return {
      value: "", textContent: "", className: "", hidden: true, disabled: false, children: [], listeners: {}, valid: true,
      addEventListener(name, callback) { this.listeners[name] = callback; },
      reportValidity() { return this.valid; },
      append(...children) { this.children.push(...children); },
      replaceChildren(...children) { this.children = [...children]; }
    };
  }
  for (const match of fs.readFileSync(path.join(webRoot, page), "utf8").matchAll(/\bid="([^"]+)"/g)) nodes.set(match[1], element());
  const sandbox = {
    URL, Intl, Date,
    document: {
      currentScript: { src: `https://example.invalid${contextPath}assets/js/publico.js` },
      getElementById(id) { return nodes.get(id); },
      createElement() { return element(); }
    },
    // Any attempt to read a session or demo is a regression for public pages.
    get sessionStorage() { throw new Error("Public pages must not access sessions"); },
    async fetch(url, options) {
      requests.push({ url: new URL(url), options });
      return respond(requests.at(-1));
    }
  };
  vm.runInNewContext(script, sandbox);
  return {
    nodes, requests,
    submit: () => nodes.get(page === "permisos.html" ? "permitForm" : "statisticsForm").listeners.submit({ preventDefault() {} }),
    input: id => nodes.get(id).listeners.input()
  };
}

for (const contextPath of ["/", "/carga-uy/"]) {
  test(`CU-25: anonymous lookup resolves under ${contextPath} without a token or session`, async () => {
    const app = boot({ contextPath });
    app.nodes.get("registrationNumber").value = "210000000019";
    await app.submit();
    assert.equal(app.requests[0].url.pathname, `${contextPath}api/public/companies/210000000019/permits`);
    assert.equal(app.requests[0].options.credentials, "omit");
    assert.equal(app.requests[0].options.headers.Authorization, undefined);
    assert.equal(app.nodes.get("companyState").textContent, "Habilitada");
    assert.equal(app.nodes.get("permitsState").textContent, "Vigentes");
    assert.equal(app.nodes.get("permitResult").hidden, false);
  });
}

test("CU-25: expired, future and absent permits have distinct visible text", async () => {
  for (const [permitsStatus, expected] of [["EXPIRED", /vencidos/], ["NOT_YET_VALID", /aún no vigentes/], ["NO_PERMITS", /Sin permisos/]]) {
    const app = boot({ respond: () => response({ enabled: false, permitsStatus }) });
    app.nodes.get("registrationNumber").value = "210000000019";
    await app.submit();
    assert.equal(app.nodes.get("companyState").textContent, "No habilitada");
    assert.match(app.nodes.get("permitsState").textContent, expected);
    assert.equal(app.nodes.get("permitsState").className, "public-negative");
  }
});

test("CU-25: nonexistent company and connection errors show a clear message and allow retry", async () => {
  for (const respond of [
    () => response({ message: "No se encontró una empresa registrada con ese RUT." }, 404),
    () => { throw new Error("offline"); }
  ]) {
    const app = boot({ respond });
    app.nodes.get("registrationNumber").value = "999999999999";
    await app.submit();
    assert.match(app.nodes.get("permitStatus").textContent, /No se encontró|No se pudo conectar/);
    assert.equal(app.nodes.get("permitResult").hidden, true);
    assert.equal(app.nodes.get("permitSubmit").disabled, false);
  }
});

test("CU-25: editing a lookup hides its previous result and ignores an old pending response", async () => {
  let resolve;
  const app = boot({ respond: () => new Promise(done => { resolve = done; }) });
  app.nodes.get("registrationNumber").value = "210000000019";
  const pending = app.submit();
  assert.equal(app.nodes.get("permitSubmit").disabled, true);
  app.nodes.get("registrationNumber").value = "999999999999";
  app.input("registrationNumber");
  resolve(response({ enabled: true, permitsStatus: "VALID" }));
  await pending;
  assert.equal(app.nodes.get("permitResult").hidden, true);
  assert.equal(app.nodes.get("permitStatus").textContent, "");
  assert.equal(app.nodes.get("permitSubmit").disabled, false);
});

test("CU-24: statistics render counts and reserved groups; selected year uses the public API", async () => {
  const app = boot({ page: "publico.html", respond: () => response(statistics()) });
  await settle();
  assert.equal(app.requests[0].url.pathname, "/carga-uy/api/public/statistics");
  assert.equal(app.requests[0].options.credentials, "omit");
  assert.equal(app.nodes.get("enabledCompanies").textContent, "8");
  assert.equal(app.nodes.get("enabledVehicles").textContent, "Dato reservado");
  const rows = app.nodes.get("completedTrips").children;
  assert.equal(rows[0].children[1].textContent, "Dato reservado");
  assert.equal(rows[1].children[1].textContent, "31");
  app.nodes.get("statisticsYear").value = "2025";
  app.input("statisticsYear");
  assert.equal(app.nodes.get("statisticsResult").hidden, true);
  await app.submit();
  assert.equal(app.requests.at(-1).url.searchParams.get("year"), "2025");
});

test("CU-24: January empty periods and failed services remain readable and retryable", async () => {
  const app = boot({ page: "publico.html", respond: () => response({ ...statistics(), completedTrips: [] }) });
  await settle();
  assert.match(app.nodes.get("completedTrips").children[0].children[0].textContent, /no hay meses cerrados/);
  const failed = boot({ page: "publico.html", respond: () => response({ message: "internal details" }, 500) });
  await settle();
  assert.match(failed.nodes.get("statisticsStatus").textContent, /servicio no está disponible/);
  assert.equal(failed.nodes.get("statisticsResult").hidden, true);
  assert.equal(failed.nodes.get("statisticsSubmit").disabled, false);
});
