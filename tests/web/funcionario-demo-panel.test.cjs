const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const script = fs.readFileSync(path.resolve(__dirname, "../../carga-web/src/main/webapp/assets/js/funcionario-demo-panel.js"), "utf8");
const settle = () => new Promise(resolve => setImmediate(resolve));

function boot(mode = "demo") {
  const ids = ["officialDemoDashboard", "officialDemoDashboardStatus", "demoPendingApplications", "demoActiveCompanies", "demoActiveTrips", "demoOpenCases"];
  const elements = Object.fromEntries(ids.map(id => [id, { hidden: true, textContent: "" }]));
  let data = {
    "/company-applications?status=PENDING": [{ id: 1 }, { id: 2 }],
    "/company-applications/companies": [{ active: true }, { active: false }],
    "/monitoring/trips?status=IN_PROGRESS&page=0&size=20": { total: 3 },
    "/inspection-cases": [{ status: "DETECTED" }, { status: "CONFIRMED" }, { status: "IN_RESPONSE_PERIOD" }]
  };
  const window = { CargaApi: { getSession: () => ({ mode, user: {} }), isOfficial: () => true,
    apiFetch: async url => { if (!data[url]) throw new Error("fallo"); return data[url]; } } };
  vm.runInNewContext(script, { window, document: { getElementById: id => elements[id] } });
  return { window, elements, setData: value => { data = value; } };
}

test("el panel de funcionario resume datos de prueba y se puede actualizar", async () => {
  const app = boot(); await settle();
  assert.equal(app.elements.officialDemoDashboard.hidden, false);
  assert.deepEqual(["demoPendingApplications", "demoActiveCompanies", "demoActiveTrips", "demoOpenCases"].map(id => app.elements[id].textContent), [2, 1, 3, 2]);
  app.setData({}); await app.window.CargaRefreshOfficialDemo();
  assert.match(app.elements.officialDemoDashboardStatus.textContent, /No se pudieron cargar/);
  assert.equal(app.elements.demoActiveTrips.textContent, "—");
});

test("el panel ficticio no se muestra en una sesión real", () => {
  const app = boot("api");
  assert.equal(app.elements.officialDemoDashboard.hidden, true);
  assert.equal(app.window.CargaRefreshOfficialDemo, undefined);
});
