(function () {
  "use strict";

  const { apiFetch, appUrl, requireRole, clearSession } = window.CargaApi;
  const session = requireRole("AUTHORITY", "backoffice");
  if (!session) {
    return;
  }

  const status = document.querySelector("#pageStatus");
  const numberFormat = new Intl.NumberFormat("es-UY", { maximumFractionDigits: 2 });
  const percentFormat = new Intl.NumberFormat("es-UY", { style: "percent", maximumFractionDigits: 1 });
  const infractionLabels = {
    OVERWEIGHT: "Exceso de peso (CU-08)",
    EXPIRED_PERMIT: "ITV vencida con actividad (CU-09)",
    UNDECLARED_TRIP: "Actividad sin viaje (CU-10)"
  };
  const header = document.querySelector("#appHeader");
  if (header && !header.innerHTML.trim()) {
    header.innerHTML = `
      <a class="brand-line brand-link" href="${appUrl("backoffice/autoridades/index.html")}">
        <span class="brand-mark" aria-hidden="true">cu</span><span>carga.uy</span><span class="scope-pill">Portal interno</span>
      </a>
      <nav class="app-nav" aria-label="Menú principal">
        <a aria-current="page" href="${appUrl("backoffice/autoridades/index.html")}">Panel de autoridad</a>
      </nav>
      <div class="account-menu"><span id="accountEmail"></span>
        <button class="secondary-button compact-button" id="logoutButton" type="button">Salir</button>
      </div>`;
    document.querySelector("#accountEmail").textContent = session.user.email || "Autoridad";
    document.querySelector("#logoutButton").addEventListener("click", () => {
      clearSession("backoffice");
      window.location.replace(appUrl("backoffice/index.html?reason=logout"));
    });
  }

  function setStatus(message, type = "") {
    status.textContent = message;
    status.className = `status-message ${type}`;
  }

  function fillTable(tableId, stateId, rows, values) {
    const table = document.querySelector(`#${tableId}`);
    const state = document.querySelector(`#${stateId}`);
    const body = table.querySelector("tbody");
    body.replaceChildren();
    if (rows.length === 0) {
      state.textContent = "No hay datos para mostrar.";
      table.hidden = true;
      state.hidden = false;
      return;
    }
    rows.forEach((row) => {
      const tr = document.createElement("tr");
      values(row).forEach((value) => {
        const td = document.createElement("td");
        td.textContent = value;
        tr.append(td);
      });
      body.append(tr);
    });
    table.hidden = false;
    state.hidden = true;
  }

  function render(dashboard) {
    document.querySelector("#enabledCompanies").textContent = numberFormat.format(dashboard.enabledCompanies);
    document.querySelector("#enabledVehicles").textContent = numberFormat.format(dashboard.enabledVehicles);
    document.querySelector("#totalDetected").textContent = numberFormat.format(dashboard.totalDetected);
    document.querySelector("#confirmationRate").textContent = percentFormat.format(dashboard.confirmationRate);
    document.querySelector("#confirmedCount").textContent =
      `${numberFormat.format(dashboard.totalConfirmed)} confirmadas`;

    fillTable("tripsTable", "tripsState", dashboard.tripsByMonth, (row) => [
      /^\d{4}-\d{2}$/.test(row.period) ? `${row.period.slice(5)}/${row.period.slice(0, 4)}` : row.period,
      numberFormat.format(row.trips)
    ]);
    fillTable("cargoTable", "cargoState", dashboard.cargoByIndustry, (row) => [
      row.industry, numberFormat.format(row.volume)
    ]);
    fillTable("infractionsTable", "infractionsState", dashboard.infractionsByType, (row) => [
      infractionLabels[row.type] || "Tipo desconocido",
      numberFormat.format(row.detected),
      numberFormat.format(row.confirmed)
    ]);
  }

  async function loadDashboard() {
    setStatus("Cargando indicadores…");
    try {
      render(await apiFetch("/authority/dashboard", { scope: "backoffice", requiredRole: "AUTHORITY" }));
      setStatus("Indicadores actualizados.", "success");
    } catch (error) {
      setStatus(error.message, "error");
    }
  }

  document.querySelector("#exportCsvButton").addEventListener("click", async (event) => {
    const button = event.currentTarget;
    button.disabled = true;
    try {
      const csv = await apiFetch("/authority/dashboard/export.csv", {
        scope: "backoffice",
        requiredRole: "AUTHORITY",
        responseType: "blob"
      });
      const url = URL.createObjectURL(csv);
      const link = document.createElement("a");
      link.href = url;
      link.download = "dashboard-autoridad.csv";
      link.click();
      setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      setStatus(error.message, "error");
    } finally {
      button.disabled = false;
    }
  });

  window.addEventListener("pageshow", () => {
    if (requireRole("AUTHORITY", "backoffice")) {
      document.body.hidden = false;
    }
  });
  window.addEventListener("pagehide", () => {
    document.body.hidden = true;
  });
  document.body.hidden = false;
  loadDashboard();
})();
