(function () {
  "use strict";

  const { apiFetch, appUrl, requireResponsible } = window.CargaApi;
  if (!requireResponsible()) {
    return;
  }
  const rows = document.querySelector("#tripRows");
  const table = document.querySelector("#tripTable");
  const state = document.querySelector("#listState");
  const status = document.querySelector("#pageStatus");
  const refresh = document.querySelector("#refreshButton");
  const statuses = {
    ASSIGNED: { label: "Asignado", className: "assigned" },
    IN_PROGRESS: { label: "En curso", className: "in-progress" },
    FINISHED: { label: "Finalizado", className: "finished" }
  };

  function cell(row, value) {
    const element = document.createElement("td");
    element.textContent = value == null || value === "" ? "Sin información" : value;
    row.append(element);
    return element;
  }

  function render(trips) {
    rows.replaceChildren();
    trips.forEach((trip) => {
      const row = document.createElement("tr");
      const link = document.createElement("a");
      link.href = appUrl(`detalle-viaje.html?id=${encodeURIComponent(trip.id)}`);
      link.textContent = `#${trip.id}`;
      link.setAttribute("aria-label", `Ver detalle del viaje #${trip.id}`);
      cell(row, "").replaceChildren(link);
      const route = cell(row, "");
      const guide = document.createElement("strong");
      guide.textContent = trip.guide ? `Guía #${trip.guide.id}` : "Sin guía";
      const routeText = document.createElement("span");
      routeText.className = "cell-detail";
      routeText.textContent = trip.guide
        ? `${trip.guide.origin || "Sin origen"} → ${trip.guide.destination || "Sin destino"}` : "Sin recorrido";
      route.replaceChildren(guide, routeText);
      cell(row, trip.vehicle && trip.vehicle.plate);
      cell(row, trip.driver && trip.driver.name);
      const badge = document.createElement("span");
      const entry = statuses[trip.status];
      badge.className = `status-badge ${entry ? entry.className : "unknown"}`;
      badge.textContent = entry ? entry.label : "Sin estado";
      badge.title = badge.textContent;
      cell(row, "").replaceChildren(badge);
      rows.append(row);
    });
    document.querySelector("#tripCount").textContent = `(${trips.length})`;
    table.hidden = trips.length === 0;
    state.hidden = trips.length > 0;
    state.textContent = "Todavía no hay viajes registrados para tu empresa.";
  }

  async function loadTrips() {
    refresh.disabled = true;
    table.hidden = true;
    rows.replaceChildren();
    document.querySelector("#tripCount").textContent = "";
    state.hidden = false;
    state.textContent = "Cargando viajes…";
    status.textContent = "";
    status.className = "status-message";
    try {
      const trips = await apiFetch("/empresa/viajes");
      if (!Array.isArray(trips)) {
        throw new Error("El servidor devolvió un listado de viajes no válido.");
      }
      render(trips);
    } catch (error) {
      state.textContent = "No pudimos cargar los viajes. Usá Actualizar para reintentar.";
      status.textContent = error.message;
      status.className = "status-message error";
    } finally {
      refresh.disabled = false;
    }
  }

  refresh.addEventListener("click", loadTrips);
  loadTrips();
})();
