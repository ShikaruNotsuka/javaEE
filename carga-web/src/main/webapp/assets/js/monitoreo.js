(function () {
  "use strict";
  const api = window.CargaApi;
  const ui = window.CargaUi;
  const session = api.getSession("frontoffice");
  if (!session || !api.isOfficial(session.user)) return;
  const find = id => document.getElementById(id);
  const fetchOfficial = path => api.apiFetch(path, { scope: "frontoffice", requiredRole: "OFFICIAL" });
  const filters = ["status", "companyId", "from", "to", "size"];
  const inputs = ["filterStatus", "filterCompany", "filterFrom", "filterTo", "filterSize"];
  let page = 0;
  let total = 0;
  let applied = new URLSearchParams({ size: "20" });
  let listRevision = 0;
  let detailRevision = 0;
  let inboxAvailable = false;
  // Shared integration point for CU-23b. No dead link while its page is absent.
  const inbox = api.appUrl("frontoffice/funcionarios/infracciones.html");
  const inboxReady = (async () => {
    try { inboxAvailable = (await fetch(inbox, { method: "HEAD", cache: "no-store" })).ok; } catch { }
  })();

  function cell(row, value) { const node = ui.text("td", value); row.append(node); return node; }
  function updateUrl(tripId, replace = false) {
    const params = new URLSearchParams(applied);
    params.set("page", String(page));
    if (tripId) params.set("tripId", String(tripId));
    window.history[replace ? "replaceState" : "pushState"]({}, "", `?${params}`);
  }
  function closeDetail() {
    detailRevision++;
    find("tripDetail").hidden = true;
    find("detailContent").hidden = true;
    updateUrl();
  }
  async function showDetail(id, navigate = true) {
    const revision = ++detailRevision;
    if (navigate) updateUrl(id);
    find("tripDetail").hidden = false;
    find("detailContent").hidden = true;
    ui.status(find("detailStatus"), "Cargando detalle…");
    find("detailTitle").textContent = `Viaje #${id}`;
    if (navigate) find("detailTitle").focus();
    try {
      const data = await fetchOfficial(`/monitoring/trips/${encodeURIComponent(id)}`);
      await inboxReady;
      if (revision !== detailRevision) return;
      const trip = data.trip;
      ui.details(find("guideDetails"), [
        ["Guía", `#${trip.guide.id}`], ["Estado", ui.tripStatus(trip.status)],
        ["Empresa", trip.company.tradeName], ["RUT", trip.company.registrationNumber], ["Vehículo", trip.vehicle.licensePlate],
        ["Origen", trip.guide.origin], ["Destino", trip.guide.destination], ["Tipo de carga", trip.guide.clientIndustry],
        ["Volumen de carga", trip.guide.cargoVolume], ["Fecha de la guía", ui.date(trip.guide.guideAt)],
        ["Inicio", trip.startedAt ? ui.date(trip.startedAt) : "Sin inicio registrado"],
        ["Finalización", trip.finishedAt ? ui.date(trip.finishedAt) : "Sin finalización registrada"]
      ]);
      const position = data.lastPosition;
      find("lastPosition").textContent = position
        ? `${position.latitude}, ${position.longitude} · ${ui.date(position.recordedAt)} · ${position.nodeName}`
        : "No hay posiciones registradas para este viaje.";
      const timeline = [
        ...ui.list(data.events).map(event => ({ at: event.eventAt, id: `e-${event.id}`, title: ui.tripEvent(event.type),
          description: [event.description, event.volume != null ? `Volumen: ${event.volume}` : ""].filter(Boolean).join(" · ") })),
        ...ui.list(data.weighings).map(weight => ({ at: weight.recordedAt, id: `w-${weight.id}`, title: "Pesaje",
          description: `${weight.recordedWeight} · ${weight.tollName || weight.nodeName}` }))
      ].sort((a, b) => (api.parseDateTime(a.at)?.getTime() || 0) - (api.parseDateTime(b.at)?.getTime() || 0) || a.id.localeCompare(b.id));
      find("monitoringTimeline").replaceChildren();
      for (const item of timeline) {
        const node = document.createElement("li");
        const time = ui.text("time", ui.date(item.at)); time.dateTime = item.at;
        node.append(ui.text("h4", item.title), time);
        if (item.description) node.append(ui.text("p", item.description));
        find("monitoringTimeline").append(node);
      }
      if (!timeline.length) find("monitoringTimeline").append(ui.text("li", "Todavía no hay eventos ni pesajes registrados."));
      find("monitoringCases").replaceChildren();
      const caseLabels = { DETECTED: "Detectado", NOTIFIED: "Notificado", IN_RESPONSE_PERIOD: "Descargo en proceso", CONFIRMED: "Confirmado", DISMISSED: "Desestimado" };
      const caseTypeLabels = { OVERWEIGHT: "Exceso de carga", EXCESS_WEIGHT: "Exceso de carga", EXPIRED_PERMIT: "Sin habilitación / ITV vencida", UNDECLARED_TRIP: "Viaje sin guía", ROUTE_DEVIATION: "Desvío de ruta" };
      for (const inspection of ui.list(data.cases)) {
        const node = document.createElement("article"); node.className = "monitoring-case";
        node.append(ui.text("h4", `Caso #${inspection.id} · ${caseTypeLabels[inspection.caseType] || "Tipo desconocido"}`), ui.text("p", caseLabels[inspection.status] || "Estado desconocido"),
          ui.text("p", inspection.evidence || "Sin evidencia adicional."), ui.text("p", `Detección: ${ui.date(inspection.originatedAt)}`));
        if (inboxAvailable) {
          const link = ui.text("a", "Abrir en Infracciones");
          const url = new URL(inbox); url.searchParams.set("caseId", inspection.id); url.searchParams.set("tripId", trip.id); url.searchParams.set("vehicleId", trip.vehicle.id);
          link.href = url.href; node.append(link);
        }
        find("monitoringCases").append(node);
      }
      if (!data.cases.length) find("monitoringCases").append(ui.text("p", "No hay casos de fiscalización asociados a este viaje."));
      find("detailContent").hidden = false;
      ui.status(find("detailStatus"), "Detalle actualizado.", "success");
    } catch (error) {
      if (revision === detailRevision) ui.status(find("detailStatus"), error.message, "error");
    }
  }
  async function loadList() {
    const revision = ++listRevision;
    find("monitoringTable").hidden = true;
    find("previousPage").disabled = find("nextPage").disabled = true;
    find("tripListState").textContent = "Cargando viajes…";
    ui.status(find("monitoringStatus"));
    const params = new URLSearchParams(applied); params.set("page", String(page));
    try {
      const data = await fetchOfficial(`/monitoring/trips?${params}`);
      if (revision !== listRevision) return;
      const items = ui.list(data.items);
      total = data.total;
      find("monitoringRows").replaceChildren();
      for (const trip of items) {
        const row = document.createElement("tr");
        cell(row, `#${trip.id}`); cell(row, "").replaceChildren(ui.badge(trip.status, ui.tripStatuses));
        cell(row, trip.company.tradeName); cell(row, trip.vehicle.licensePlate);
        cell(row, `${trip.guide.origin} → ${trip.guide.destination}`);
        cell(row, "").replaceChildren(ui.text("span", `Guía: ${ui.date(trip.guide.guideAt)}`),
          ui.text("span", trip.finishedAt ? `Fin: ${ui.date(trip.finishedAt)}` : trip.startedAt ? `Inicio: ${ui.date(trip.startedAt)}` : "Sin inicio registrado", "cell-detail"));
        cell(row, "").replaceChildren(ui.button("Ver detalle", () => showDetail(trip.id)));
        find("monitoringRows").append(row);
      }
      find("monitoringTable").hidden = !items.length;
      find("tripListState").textContent = items.length ? `${total} viajes encontrados.` : "No hay viajes para los filtros seleccionados.";
      find("pageLabel").textContent = `Página ${page + 1} de ${Math.max(1, Math.ceil(total / data.size))}`;
      find("previousPage").disabled = page === 0;
      find("nextPage").disabled = (page + 1) * data.size >= total;
    } catch (error) {
      if (revision === listRevision) {
        find("tripListState").textContent = "No se pudo cargar el listado.";
        ui.status(find("monitoringStatus"), error.message, "error");
      }
    }
  }
  find("monitoringFilters").addEventListener("submit", event => {
    event.preventDefault();
    if (!find("monitoringFilters").reportValidity()) return;
    if (find("filterFrom").value && find("filterTo").value && find("filterFrom").value > find("filterTo").value) {
      ui.status(find("monitoringStatus"), "La fecha desde no puede ser posterior a la fecha hasta.", "error"); return;
    }
    applied = new URLSearchParams();
    inputs.forEach((id, index) => { if (find(id).value) applied.set(filters[index], find(id).value); });
    page = 0; closeDetail(); loadList();
  });
  find("clearFilters").addEventListener("click", () => {
    inputs.forEach(id => { find(id).value = id === "filterSize" ? "20" : ""; });
    applied = new URLSearchParams({ size: "20" }); page = 0; closeDetail(); loadList();
  });
  find("refreshTrips").addEventListener("click", () => {
    loadList(); const id = new URLSearchParams(window.location.search).get("tripId"); if (id) showDetail(id, false);
  });
  find("previousPage").addEventListener("click", () => { if (page > 0) { page--; closeDetail(); loadList(); } });
  find("nextPage").addEventListener("click", () => { if ((page + 1) * Number(applied.get("size") || 20) < total) { page++; closeDetail(); loadList(); } });
  find("closeTripDetail").addEventListener("click", closeDetail);
  async function restore() {
    const params = new URLSearchParams(window.location.search);
    applied = new URLSearchParams();
    filters.forEach((name, index) => {
      const value = params.get(name) || (name === "size" ? "20" : "");
      find(inputs[index]).value = value;
      if (value) applied.set(name, value);
    });
    page = /^\d+$/.test(params.get("page") || "") ? Number(params.get("page")) : 0;
    detailRevision++; find("tripDetail").hidden = true;
    loadList();
    const id = params.get("tripId"); if (/^[1-9]\d*$/.test(id || "")) showDetail(id, false);
  }
  window.addEventListener("popstate", restore);
  (async () => {
    const selectedCompany = new URLSearchParams(window.location.search).get("companyId");
    if (selectedCompany && /^[1-9]\d*$/.test(selectedCompany)) {
      const option = ui.text("option", `Empresa #${selectedCompany}`); option.value = selectedCompany; find("filterCompany").append(option);
    }
    restore();
    try {
      const companies = ui.list(await fetchOfficial("/company-applications/companies"));
      const value = find("filterCompany").value;
      find("filterCompany").replaceChildren();
      const all = ui.text("option", "Todas las empresas"); all.value = ""; find("filterCompany").append(all);
      for (const company of companies) {
        const option = ui.text("option", `${company.tradeName || company.commercialName || company.legalName} · ${company.registrationNumber || company.rut}`);
        option.value = company.id; find("filterCompany").append(option);
      }
      if (value && !companies.some(c => String(c.id) === value)) {
        const option = ui.text("option", `Empresa #${value}`); option.value = value; find("filterCompany").append(option);
      }
      find("filterCompany").value = value;
    } catch (error) { ui.status(find("companyStatus"), `No se pudieron cargar las empresas. ${error.message}`, "error"); }
  })();
})();
