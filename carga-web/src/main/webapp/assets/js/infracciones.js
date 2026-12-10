(function () {
  "use strict";

  const api = window.CargaApi;
  const ui = window.CargaUi;
  const session = api?.getSession("frontoffice");
  if (!session || !api.isOfficial(session.user)) return;

  const CASE_TYPE_LABELS = {
    OVERWEIGHT: "Exceso de carga",
    EXCESS_WEIGHT: "Exceso de carga",
    EXPIRED_PERMIT: "Sin habilitación / ITV vencida",
    UNDECLARED_TRIP: "Viaje sin guía",
    ROUTE_DEVIATION: "Desvío de ruta"
  };

  const CASE_STATUSES = {
    DETECTED: ["Detectado", "in-progress"],
    NOTIFIED: ["Notificado", "assigned"],
    IN_RESPONSE_PERIOD: ["Descargo en proceso", "assigned"],
    CONFIRMED: ["Confirmado", "rejected"],
    DISMISSED: ["Desestimado", "finished"]
  };

  const ACTION_TYPE_LABELS = {
    DETECTED: "Detección automática",
    NOTIFIED: "Notificación cursada",
    RESPONSE_SUBMITTED: "Descargo presentado",
    DEFENSE_SUBMITTED: "Descargo presentado",
    CASE_DETECTED: "Detección automática",
    CASE_CONFIRMED: "Infracción confirmada",
    CASE_DISMISSED: "Caso desestimado",
    CONFIRMED: "Infracción confirmada",
    DISMISSED: "Caso desestimado"
  };

  const pageStatus = document.getElementById("pageStatus");
  const filterForm = document.getElementById("infraccionesFilterForm");
  const statusFilter = document.getElementById("statusFilter");
  const caseTypeFilter = document.getElementById("caseTypeFilter");
  const resetFiltersButton = document.getElementById("resetFiltersButton");
  const refreshCasesButton = document.getElementById("refreshCasesButton");

  const casesCount = document.getElementById("casesCount");
  const casesState = document.getElementById("casesState");
  const casesTableWrap = document.getElementById("casesTableWrap");
  const caseRows = document.getElementById("caseRows");

  const caseDetailPanel = document.getElementById("caseDetailPanel");
  const caseDetailTitle = document.getElementById("caseDetailTitle");
  const caseDetailStatus = document.getElementById("caseDetailStatus");
  const backToInboxButton = document.getElementById("backToInboxButton");
  const caseSummaryGrid = document.getElementById("caseSummaryGrid");
  const caseEvidenceGrid = document.getElementById("caseEvidenceGrid");
  const caseRouteHistoryBox = document.getElementById("caseRouteHistoryBox");
  const caseLeafletMap = document.getElementById("caseLeafletMap");
  const caseRouteHistoryList = document.getElementById("caseRouteHistoryList");
  const caseResolutionBox = document.getElementById("caseResolutionBox");
  const caseResolutionGrid = document.getElementById("caseResolutionGrid");
  const resolveCaseForm = document.getElementById("resolveCaseForm");
  const resolutionReasonInput = document.getElementById("resolutionReasonInput");
  const reasonCharCount = document.getElementById("reasonCharCount");
  const confirmCaseButton = document.getElementById("confirmCaseButton");
  const dismissCaseButton = document.getElementById("dismissCaseButton");
  const caseActionsEmpty = document.getElementById("caseActionsEmpty");
  const caseActionsTimeline = document.getElementById("caseActionsTimeline");

  const initialParams = new URLSearchParams(window.location.search);
  let vehicleIdFilter = initialParams.get("vehicleId") || "";
  let initialCaseId = initialParams.get("caseId") || "";
  if (initialParams.get("status")) statusFilter.value = initialParams.get("status");
  if (initialParams.get("caseType")) caseTypeFilter.value = initialParams.get("caseType");

  let cases = [];
  let currentCase = null;
  let leafletMapInstance = null;
  let leafletLayerGroup = null;

  function parsePolylinePoints(raw) {
    if (!raw) return [];
    if (Array.isArray(raw)) return raw;
    try {
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }

  function renderRouteDeviationHistoryAndMap(detail) {
    if (!caseRouteHistoryBox || !caseRouteHistoryList) return;
    const trip = detail.trip || {};
    const expectedPoints = parsePolylinePoints(trip.routePolyline);
    const history = Array.isArray(trip.positionsHistory) ? [...trip.positionsHistory] : [];
    if (detail.trackingPosition && !history.some(p => p.id === detail.trackingPosition.id
        || (p.latitude === detail.trackingPosition.latitude && p.longitude === detail.trackingPosition.longitude))) {
      history.push(detail.trackingPosition);
    }

    const shouldShow = detail.caseType === "ROUTE_DEVIATION"
      || expectedPoints.length > 0
      || history.length > 0;

    caseRouteHistoryList.replaceChildren();
    if (!shouldShow) {
      caseRouteHistoryBox.hidden = true;
      return;
    }

    caseRouteHistoryBox.hidden = false;

    history.forEach((pos, idx) => {
      const isTrigger = detail.trackingPosition && (
        (pos.id && pos.id === detail.trackingPosition.id) ||
        (pos.latitude === detail.trackingPosition.latitude && pos.longitude === detail.trackingPosition.longitude)
      );
      const li = document.createElement("li");
      li.append(
        ui.text("h3", `Punto #${idx + 1}${isTrigger ? " · Desvío detectado" : ""}`),
        ui.text("time", `${formatTimestamp(pos.recordedAt)}${pos.nodeName ? ` · ${pos.nodeName}` : ""}`),
        ui.text("p", `Coordenadas: ${pos.latitude}, ${pos.longitude}`, "event-description")
      );
      caseRouteHistoryList.append(li);
    });

    if (typeof window.L !== "undefined" && caseLeafletMap && typeof caseLeafletMap.getBoundingClientRect === "function") {
      try {
        if (!leafletMapInstance) {
          leafletMapInstance = window.L.map(caseLeafletMap).setView([-34.65, -56.60], 8);
          window.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 18,
            attribution: "&copy; OpenStreetMap"
          }).addTo(leafletMapInstance);
          leafletLayerGroup = window.L.layerGroup().addTo(leafletMapInstance);
        }
        leafletLayerGroup.clearLayers();
        const bounds = [];

        if (expectedPoints.length >= 2) {
          window.L.polyline(expectedPoints, {
            color: "#2563eb",
            weight: 4,
            dashArray: "8, 6",
            opacity: 0.85
          }).bindPopup("Ruta autorizada (OSRM)").addTo(leafletLayerGroup);
          expectedPoints.forEach(pt => bounds.push(pt));
        }

        const actualCoords = history
          .filter(p => typeof p.latitude === "number" && typeof p.longitude === "number")
          .map(p => [p.latitude, p.longitude]);

        if (actualCoords.length >= 2) {
          window.L.polyline(actualCoords, {
            color: "#f97316",
            weight: 3.5,
            opacity: 0.9
          }).bindPopup("Camino recorrido por el vehículo").addTo(leafletLayerGroup);
        }

        history.forEach((p, idx) => {
          if (typeof p.latitude !== "number" || typeof p.longitude !== "number") return;
          const isDeviation = detail.trackingPosition && (
            (p.id && p.id === detail.trackingPosition.id) ||
            (p.latitude === detail.trackingPosition.latitude && p.longitude === detail.trackingPosition.longitude)
          );
          const coord = [p.latitude, p.longitude];
          bounds.push(coord);
          window.L.circleMarker(coord, {
            radius: isDeviation ? 8 : 5,
            color: isDeviation ? "#dc2626" : "#ea580c",
            fillColor: isDeviation ? "#ef4444" : "#fb923c",
            fillOpacity: 0.9,
            weight: 2
          }).bindPopup(
            `<strong>#${idx + 1} ${isDeviation ? "Desvío detectado" : "Posición GPS"}</strong><br>` +
            `Coords: ${p.latitude}, ${p.longitude}<br>` +
            `Fecha: ${formatTimestamp(p.recordedAt)}`
          ).addTo(leafletLayerGroup);
        });

        setTimeout(() => {
          leafletMapInstance.invalidateSize();
          if (bounds.length > 0) {
            leafletMapInstance.fitBounds(bounds, { padding: [24, 24], maxZoom: 12 });
          }
        }, 60);
      } catch {
        // Ignorar si Leaflet no está cargado en entorno headless de test
      }
    }
  }

  function formatTimestamp(value) {
    if (value == null || value === "") return "Sin fecha";
    return ui.date(value);
  }

  function caseTypeLabel(caseType) {
    return CASE_TYPE_LABELS[caseType] || (caseType ? "Tipo desconocido" : "Sin información");
  }

  function isResolved(inspectionCase) {
    if (!inspectionCase) return false;
    return inspectionCase.status === "CONFIRMED"
      || inspectionCase.status === "DISMISSED"
      || Boolean(inspectionCase.resolution);
  }

  function updateCharCounter() {
    const length = (resolutionReasonInput.value || "").length;
    reasonCharCount.textContent = `${length} / 1000 caracteres`;
  }

  function syncUrl(selectedCaseId) {
    const query = new URLSearchParams();
    if (statusFilter.value) query.set("status", statusFilter.value);
    if (caseTypeFilter.value) query.set("caseType", caseTypeFilter.value);
    if (vehicleIdFilter) query.set("vehicleId", vehicleIdFilter);
    if (selectedCaseId) query.set("caseId", String(selectedCaseId));
    const search = query.toString();
    window.history?.replaceState?.(null, "", `${window.location.pathname}${search ? `?${search}` : ""}`);
  }

  function renderCasesTable() {
    caseRows.replaceChildren();
    casesCount.textContent = `(${cases.length})`;
    casesTableWrap.hidden = cases.length === 0;
    casesState.hidden = cases.length > 0;
    if (!cases.length) {
      casesState.textContent = "No hay casos de fiscalización para los filtros seleccionados.";
      return;
    }

    cases.forEach(item => {
      const tr = document.createElement("tr");
      const statusCell = document.createElement("td");
      statusCell.append(ui.badge(item.status, CASE_STATUSES));

      const actionCell = document.createElement("td");
      const openButton = ui.button(isResolved(item) ? "Ver resolución" : "Revisar caso", () => openCaseDetail(item.id));
      openButton.dataset.id = String(item.id);
      actionCell.append(openButton);

      tr.append(
        ui.text("td", `#${item.id}`),
        ui.text("td", formatTimestamp(item.originatedAt)),
        ui.text("td", caseTypeLabel(item.caseType)),
        ui.text("td", item.licensePlate || item.vehicle?.licensePlate || (item.vehicleId ? `Vehículo #${item.vehicleId}` : null), "plate-cell"),
        ui.text("td", item.companyName || item.company?.legalName || item.company?.commercialName),
        ui.text("td", item.tripId ? `#${item.tripId}` : "Sin guía"),
        statusCell,
        actionCell
      );
      caseRows.append(tr);
    });
  }

  function renderCaseDetail(detail) {
    currentCase = detail;
    caseDetailTitle.textContent = `Detalle del caso #${detail.id}`;

    const vehicle = detail.vehicle || {};
    const company = detail.company || {};
    const trip = detail.trip || null;

    const vehicleSummary = [
      vehicle.licensePlate || detail.licensePlate,
      [vehicle.brand, vehicle.model].filter(Boolean).join(" "),
      vehicle.maxAllowedWeightKg != null ? `Máx. ${vehicle.maxAllowedWeightKg} kg` : null,
      vehicle.itvValidUntil ? `ITV hasta ${api.formatCalendarDate(vehicle.itvValidUntil)}` : null
    ].filter(Boolean).join(" · ") || "Sin información";

    const companySummary = [
      company.legalName || detail.companyName,
      company.commercialName && company.commercialName !== company.legalName ? `(${company.commercialName})` : null,
      company.rut ? `RUT ${company.rut}` : null
    ].filter(Boolean).join(" ") || "Sin información";

    const tripSummary = trip
      ? `#${trip.id} (${ui.tripStatus(trip.status)}) · ${trip.origin || trip.originAddress || "—"} → ${trip.destination || trip.destinationAddress || "—"}${trip.declaredWeightKg != null ? ` · Declarado ${trip.declaredWeightKg} kg` : ""}`
      : (detail.tripId ? `#${detail.tripId}` : "Sin guía de viaje asociada");

    ui.details(caseSummaryGrid, [
      ["Estado actual", CASE_STATUSES[detail.status]?.[0] || (detail.status ? "Estado desconocido" : "Sin estado")],
      ["Tipo de infracción", caseTypeLabel(detail.caseType)],
      ["Fecha de detección", formatTimestamp(detail.originatedAt)],
      ["Vehículo involucrado", vehicleSummary],
      ["Empresa transportista", companySummary],
      ["Guía de viaje", tripSummary]
    ]);

    const evidencePairs = [
      ["Descripción del hallazgo", detail.evidence || detail.description || "Sin información"]
    ];

    if (detail.weighing) {
      const w = detail.weighing;
      evidencePairs.push(
        ["Lectura de balanza", `${w.recordedWeight != null ? `${w.recordedWeight} kg` : "—"} en ${w.tollName || "balanza"}`],
        ["Fecha de pesaje", `${formatTimestamp(w.recordedAt)}${w.source ? ` (${ui.source(w.source)})` : ""}`]
      );
    }
    if (detail.trackingPosition) {
      const pos = detail.trackingPosition;
      evidencePairs.push(
        ["Posición GPS", `${pos.latitude}, ${pos.longitude}${pos.speedKmh != null ? ` · ${pos.speedKmh} km/h` : ""}`],
        ["Fecha de posición", `${formatTimestamp(pos.recordedAt)}${pos.source ? ` (${ui.source(pos.source)})` : ""}`]
      );
    }
    if (detail.tripEvent) {
      const ev = detail.tripEvent;
      evidencePairs.push(
        ["Novedad de viaje", `${ui.tripEvent(ev.eventType)}: ${ev.description || "—"}`],
        ["Fecha de novedad", `${formatTimestamp(ev.occurredAt)}${ev.reportedByEmail ? ` · ${ev.reportedByEmail}` : ""}`]
      );
    }
    if (!detail.weighing && !detail.trackingPosition && !detail.tripEvent) {
      evidencePairs.push(["Fuente de evidencia", "Verificada sobre registros del sistema"]);
    }
    ui.details(caseEvidenceGrid, evidencePairs);
    renderRouteDeviationHistoryAndMap(detail);

    ui.details(document.getElementById("caseDefenseGrid"), [
      ["Plazo para presentar", formatTimestamp(detail.deadlineAt)],
      ["Presentado", detail.defenseSubmittedAt ? formatTimestamp(detail.defenseSubmittedAt) : "No presentado"],
      ["Descargo", detail.defenseContent || "Sin descargo presentado"]
    ]);

    const resolved = isResolved(detail);
    if (resolved) {
      const res = detail.resolution || {};
      const decisionLabel = (res.decision || detail.status) === "CONFIRMED"
        ? "Infracción confirmada"
        : "Caso desestimado";
      ui.details(caseResolutionGrid, [
        ["Decisión", decisionLabel],
        ["Funcionario actuante", res.resolvedByName || res.resolvedByEmail || "Sin información"],
        ["Fecha de resolución", formatTimestamp(res.resolvedAt)],
        ["Motivo / fundamento", res.grounds || "Sin motivo adicional especificado"]
      ]);
      caseResolutionBox.hidden = false;
      resolveCaseForm.hidden = true;
    } else {
      caseResolutionBox.hidden = true;
      resolveCaseForm.hidden = false;
      resolutionReasonInput.value = "";
      updateCharCounter();
    }

    const actions = Array.isArray(detail.actions) ? detail.actions : [];
    caseActionsTimeline.replaceChildren();
    caseActionsEmpty.hidden = actions.length > 0;
    actions.forEach(action => {
      const li = document.createElement("li");
      li.append(
        ui.text("h3", ACTION_TYPE_LABELS[action.actionType] || (action.actionType ? "Actuación desconocida" : "Actuación")),
        ui.text("time", `${formatTimestamp(action.performedAt)}${action.performedByEmail ? ` · ${action.performedByEmail}` : ""}`),
        ui.text("p", action.grounds, "event-description")
      );
      caseActionsTimeline.append(li);
    });

    caseDetailPanel.hidden = false;
  }

  async function openCaseDetail(caseId, statusMessage = "", statusTone = "") {
    ui.status(caseDetailStatus, statusMessage, statusTone);
    try {
      const detail = await api.apiFetch(`/inspection-cases/${caseId}`, {
        scope: "frontoffice",
        requiredRole: "OFFICIAL"
      });
      renderCaseDetail(detail);
      syncUrl(detail.id);
    } catch (error) {
      ui.status(pageStatus, error.message || "No se pudo cargar el detalle del caso.", "error");
    }
  }

  async function loadCases(preserveStatus = false) {
    if (!preserveStatus) ui.status(pageStatus, "");
    refreshCasesButton.disabled = true;
    const query = new URLSearchParams();
    if (statusFilter.value) query.set("status", statusFilter.value);
    if (caseTypeFilter.value) query.set("caseType", caseTypeFilter.value);
    if (vehicleIdFilter) query.set("vehicleId", vehicleIdFilter);
    const qs = query.toString();

    try {
      const result = await api.apiFetch(`/inspection-cases${qs ? `?${qs}` : ""}`, {
        scope: "frontoffice",
        requiredRole: "OFFICIAL"
      });
      cases = Array.isArray(result) ? result : [];
      cases.sort((a, b) => {
        const timeA = api.parseDateTime(a.originatedAt)?.getTime() || 0;
        const timeB = api.parseDateTime(b.originatedAt)?.getTime() || 0;
        return (timeB - timeA) || ((b.id || 0) - (a.id || 0));
      });
      renderCasesTable();
      syncUrl(currentCase && !caseDetailPanel.hidden ? currentCase.id : "");
    } catch (error) {
      cases = [];
      caseRows.replaceChildren();
      casesTableWrap.hidden = true;
      casesState.hidden = false;
      casesState.textContent = "No se pudieron cargar los casos de fiscalización.";
      ui.status(pageStatus, error.message || "Error al consultar casos de fiscalización.", "error");
    } finally {
      refreshCasesButton.disabled = false;
    }
  }

  async function submitResolution(action) {
    if (!currentCase) return;
    const reason = (resolutionReasonInput.value || "").trim();
    if (reason.length > 1000) {
      ui.status(caseDetailStatus, "El motivo no puede superar los 1000 caracteres.", "error");
      return;
    }

    confirmCaseButton.disabled = true;
    dismissCaseButton.disabled = true;
    ui.status(caseDetailStatus, "Procesando resolución…");

    try {
      const updated = await api.apiFetch(`/inspection-cases/${currentCase.id}/${action}`, {
        method: "POST",
        body: JSON.stringify({ reason: reason || null }),
        scope: "frontoffice",
        requiredRole: "OFFICIAL"
      });
      renderCaseDetail(updated);
      const message = action === "confirm"
        ? `Infracción #${updated.id} confirmada correctamente.`
        : `Caso #${updated.id} desestimado correctamente.`;
      ui.status(caseDetailStatus, message, "success");
      ui.status(pageStatus, message, "success");
      await loadCases(true);
    } catch (error) {
      if (error.status === 409) {
        await loadCases(true);
        await openCaseDetail(currentCase.id, error.message || "El caso ya había sido resuelto.", "error");
      } else {
        ui.status(caseDetailStatus, error.message || "No se pudo registrar la resolución.", "error");
      }
    } finally {
      confirmCaseButton.disabled = false;
      dismissCaseButton.disabled = false;
    }
  }

  resolutionReasonInput.addEventListener("input", updateCharCounter);
  confirmCaseButton.addEventListener("click", () => submitResolution("confirm"));
  dismissCaseButton.addEventListener("click", () => submitResolution("dismiss"));

  backToInboxButton.addEventListener("click", () => {
    caseDetailPanel.hidden = true;
    currentCase = null;
    syncUrl("");
  });

  filterForm.addEventListener("submit", event => {
    event.preventDefault();
    loadCases();
  });

  resetFiltersButton.addEventListener("click", () => {
    filterForm.reset();
    statusFilter.value = "";
    caseTypeFilter.value = "";
    vehicleIdFilter = "";
    loadCases();
  });

  refreshCasesButton.addEventListener("click", () => loadCases());

  (async function init() {
    await loadCases();
    if (initialCaseId) {
      await openCaseDetail(initialCaseId);
      initialCaseId = "";
    }
  })();
})();
