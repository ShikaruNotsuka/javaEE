(function () {
  "use strict";
  const { apiFetch, requireResponsible } = window.CargaApi;
  if (!requireResponsible()) return;
  const ui = window.CargaUi;
  const id = new URLSearchParams(window.location.search).get("id");
  const refresh = document.querySelector("#refreshButton");
  const state = document.querySelector("#eventState");
  const events = document.querySelector("#eventList");
  const status = document.querySelector("#pageStatus");
  if (!/^[1-9]\d*$/.test(id || "") || !Number.isSafeInteger(Number(id))) {
    state.textContent = "El identificador del viaje no es válido. Volvé al listado y seleccioná un viaje.";
    refresh.disabled = true;
    return;
  }

  async function load() {
    refresh.disabled = true;
    events.hidden = true;
    events.replaceChildren();
    document.querySelector("#eventCount").textContent = "";
    document.querySelector("#tripSummary").hidden = true;
    state.hidden = false;
    state.textContent = "Cargando viaje…";
    ui.status(status);
    try {
      const trips = ui.list(await apiFetch("/empresa/viajes"));
      const trip = trips.find((entry) => String(entry.id) === id);
      if (!trip) throw new Error("No se encontró este viaje entre los viajes de tu empresa.");
      document.querySelector("#tripTitle").textContent = `Viaje #${id}`;
      document.querySelector("#tripState").replaceChildren(ui.badge(trip.status, ui.tripStatuses));
      const guide = trip.guide || {};
      ui.details(document.querySelector("#tripDetails"), [
        ["Guía", guide.id ? `#${guide.id}` : null], ["Origen", guide.origin], ["Destino", guide.destination],
        ["Rubro del cliente", guide.clientIndustry], ["Volumen de carga", guide.cargoVolume],
        ["Fecha de la guía", ui.date(guide.guideAt)], ["Vehículo", trip.vehicle?.plate], ["Chofer", trip.driver?.name]
      ]);
      document.querySelector("#tripSummary").hidden = false;
      state.textContent = "Cargando eventos…";
      const entries = ui.list(await apiFetch(`/empresa/viajes/${id}/eventos`));
      entries.sort((a, b) => (window.CargaApi.parseDateTime(a.eventAt)?.getTime() || 0) - (window.CargaApi.parseDateTime(b.eventAt)?.getTime() || 0));
      entries.forEach((entry) => {
        const item = document.createElement("li");
        const title = ui.text("h3", ui.tripEvent(entry.type));
        const time = ui.text("time", ui.date(entry.eventAt));
        const eventDate = window.CargaApi.parseDateTime(entry.eventAt);
        if (eventDate) time.dateTime = eventDate.toISOString();
        item.append(title, time);
        if (entry.description) item.append(ui.text("p", entry.description, "event-description"));
        // B7 currently serializes volume in payload. Do not interpret it as HTML or code.
        if (entry.payload != null && entry.payload !== "") {
          const value = typeof entry.payload === "object" ? JSON.stringify(entry.payload) : String(entry.payload);
          const label = ["PARTIAL_LOAD", "PARTIAL_UNLOAD"].includes(entry.type) ? "Volumen" : "Datos del evento";
          item.append(ui.text("p", `${label}: ${value}`, "cell-detail"));
        }
        events.append(item);
      });
      document.querySelector("#eventCount").textContent = `(${entries.length})`;
      events.hidden = entries.length === 0;
      state.hidden = entries.length > 0;
      state.textContent = "El chofer todavía no sincronizó eventos de este viaje.";
    } catch (error) {
      state.textContent = "No pudimos cargar el detalle completo. Usá Actualizar para reintentar.";
      ui.status(status, error.message, "error");
    } finally {
      refresh.disabled = false;
    }
  }
  refresh.addEventListener("click", load);
  load();
})();
