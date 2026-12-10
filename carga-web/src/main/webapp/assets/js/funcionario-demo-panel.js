(function () {
  "use strict";
  const api = window.CargaApi;
  const session = api.getSession("frontoffice");
  if (!session || session.mode !== "demo" || !api.isOfficial(session.user)) return;

  const find = id => document.getElementById(id);
  const panel = find("officialDemoDashboard");
  const status = find("officialDemoDashboardStatus");
  let revision = 0;
  panel.hidden = false;

  async function load() {
    const current = ++revision;
    status.textContent = "Cargando indicadores…";
    try {
      const [applications, companies, trips, cases] = await Promise.all([
        api.apiFetch("/company-applications?status=PENDING"),
        api.apiFetch("/company-applications/companies"),
        api.apiFetch("/monitoring/trips?status=IN_PROGRESS&page=0&size=20"),
        api.apiFetch("/inspection-cases")
      ]);
      if (current !== revision) return;
      if (!Array.isArray(applications) || !Array.isArray(companies) || !Number.isInteger(trips?.total) || !Array.isArray(cases)) {
        throw new Error("Datos de prueba no disponibles.");
      }
      find("demoPendingApplications").textContent = applications.length;
      find("demoActiveCompanies").textContent = companies.filter(company => company.active).length;
      find("demoActiveTrips").textContent = trips.total;
      find("demoOpenCases").textContent = cases.filter(item => !["CONFIRMED", "DISMISSED"].includes(item.status)).length;
      status.textContent = "";
    } catch {
      if (current !== revision) return;
      for (const id of ["demoPendingApplications", "demoActiveCompanies", "demoActiveTrips", "demoOpenCases"]) find(id).textContent = "—";
      status.textContent = "No se pudieron cargar los indicadores de prueba. Usá «Actualizar todo» para reintentar.";
    }
  }
  window.CargaRefreshOfficialDemo = load;
  load();
})();
