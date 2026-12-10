(function () {
  "use strict";

  const { apiFetch, getSession, isOfficial } = window.CargaApi;
  const session = getSession("frontoffice");
  if (!session || !isOfficial(session.user)) return;

  const rows = document.querySelector("#inspectionVehicleRows");
  const table = document.querySelector("#inspectionVehiclesTable");
  const state = document.querySelector("#inspectionVehiclesState");
  const status = document.querySelector("#inspectionVehiclesStatus");
  const groupToggle = document.querySelector("#groupVehiclesByCompany");
  const count = document.querySelector("#inspectionVehicleCount");
  const sortFields = new Set(["company", "plate", "status", "permitStart", "permitEnd", "itv", "openCases"]);
  const permitLabels = {
    PERMIT_NOT_STARTED: "Aún no vigente",
    PERMIT_VALID: "Vigente",
    PERMIT_EXPIRED: "Vencido"
  };
  let vehicles = [];
  let sort = { field: "company", direction: "asc" };

  function setStatus(message, type = "") {
    status.textContent = message;
    status.className = `status-message ${type}`;
  }

  function cell(row, value, className = "") {
    const td = document.createElement("td");
    td.textContent = value == null || value === "" ? "—" : String(value);
    if (className) td.className = className;
    row.append(td);
    return td;
  }

  function renderVehicle(vehicle) {
    const row = document.createElement("tr");
    cell(row, vehicle.companyName);
    cell(row, vehicle.licensePlate, "plate-cell");
    const permit = document.createElement("span");
    const permitValid = vehicle.vehicleStatus === "PERMIT_VALID";
    permit.className = `status-badge ${permitValid ? "finished" : "unknown"}`;
    permit.textContent = permitLabels[vehicle.vehicleStatus] || (vehicle.vehicleStatus ? "Estado desconocido" : "Sin información");
    cell(row, "").replaceChildren(permit);
    cell(row, window.CargaApi.formatCalendarDate(vehicle.permitStartOn));
    const permitEnd = cell(row, window.CargaApi.formatCalendarDate(vehicle.permitExpiresOn));
    if (!permitValid) permitEnd.classList.add("expired-label");

    const itv = document.createElement("span");
    itv.className = `status-badge ${vehicle.itvValid ? "finished" : "unknown"}`;
    itv.textContent = `${vehicle.itvValid ? "Vigente" : "Vencida"} · ${window.CargaApi.formatCalendarDate(vehicle.itvExpiresOn)}`;
    cell(row, "").replaceChildren(itv);

    const cases = document.createElement("a");
    cases.href = `infracciones.html?vehicleId=${encodeURIComponent(vehicle.id)}`;
    const caseCount = vehicle.openCaseCount || 0;
    cases.textContent = `${caseCount} ${caseCount === 1 ? "caso" : "casos"}`;
    cell(row, "").replaceChildren(cases);
    return row;
  }

  function render() {
    rows.replaceChildren();
    count.textContent = `(${vehicles.length})`;
    table.hidden = vehicles.length === 0;
    state.hidden = vehicles.length > 0;
    if (!vehicles.length) {
      state.textContent = "No hay vehículos para fiscalizar.";
      return;
    }

    if (!groupToggle.checked) {
      vehicles.forEach(vehicle => rows.append(renderVehicle(vehicle)));
      return;
    }

    const groups = new Map();
    vehicles.forEach(vehicle => {
      const company = vehicle.companyName || "Empresa sin nombre";
      if (!groups.has(company)) groups.set(company, []);
      groups.get(company).push(vehicle);
    });
    for (const [companyName, companyVehicles] of groups) {
      const groupRow = document.createElement("tr");
      const heading = document.createElement("th");
      heading.scope = "rowgroup";
      heading.colSpan = 7;
      heading.textContent = companyName;
      groupRow.append(heading);
      rows.append(groupRow);
      companyVehicles.forEach(vehicle => rows.append(renderVehicle(vehicle)));
    }
  }

  async function load(message = "") {
    const params = new URLSearchParams({ sort: `${sort.field}:${sort.direction}` });
    table.hidden = true;
    state.hidden = false;
    state.textContent = "Cargando vehículos…";
    setStatus(message, message ? "success" : "");
    try {
      const result = await apiFetch(`/inspection/vehicles?${params}`);
      vehicles = Array.isArray(result) ? result : [];
      render();
    } catch (error) {
      vehicles = [];
      rows.replaceChildren();
      count.textContent = "";
      state.hidden = false;
      state.textContent = "No se pudo cargar el listado de vehículos.";
      setStatus(error.message, "error");
    }
  }

  document.querySelector("#refreshInspectionVehicles").addEventListener("click", () => load());
  groupToggle.addEventListener("change", render);
  document.querySelector("#inspectionVehicleHead").addEventListener("click", event => {
    const button = event.target.closest("button[data-sort]");
    if (!button || !sortFields.has(button.dataset.sort)) return;
    const field = button.dataset.sort;
    sort = { field, direction: sort.field === field && sort.direction === "asc" ? "desc" : "asc" };
    load();
  });

  load();
})();
