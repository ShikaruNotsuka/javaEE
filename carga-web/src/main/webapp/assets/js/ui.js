(function () {
  "use strict";
  const applicationStatuses = {
    PENDING: ["Pendiente", "assigned"], APPROVED: ["Aprobada", "finished"], REJECTED: ["Rechazada", "rejected"]
  };
  const tripStatuses = {
    ASSIGNED: ["Asignado", "assigned"], IN_PROGRESS: ["En curso", "in-progress"], FINISHED: ["Finalizado", "finished"]
  };
  const tripEvents = {
    TRIP_START: "Inicio del viaje", TRIP_END: "Viaje finalizado", INCIDENT: "Incidente",
    PARTIAL_LOAD: "Carga parcial", PARTIAL_UNLOAD: "Descarga parcial"
  };
  const sources = { SCALE: "Balanza", TRACKING: "Seguimiento GPS", GPS: "GPS", MANUAL: "Manual" };
  function tripStatus(value) { return tripStatuses[value]?.[0] || (value ? "Estado desconocido" : "Sin estado"); }
  function tripEvent(value) { return tripEvents[value] || (value ? "Evento desconocido" : "Evento"); }
  function source(value) { return sources[value] || (value ? "Fuente desconocida" : "Sin información"); }
  function text(tag, value, className = "") {
    const node = document.createElement(tag);
    node.textContent = value == null || value === "" ? "Sin información" : value;
    if (className) node.className = className;
    return node;
  }
  function status(element, message = "", type = "") {
    element.textContent = message;
    element.className = `status-message ${type}`;
  }
  function date(value) {
    return window.CargaApi.formatDateTime(value);
  }
  function badge(value, entries = applicationStatuses) {
    const [label, className] = entries[value] || [value ? "Estado desconocido" : "Sin estado", "unknown"];
    return text("span", label, `status-badge ${className}`);
  }
  function details(element, entries) {
    element.replaceChildren();
    entries.forEach(([label, value]) => {
      const group = document.createElement("div");
      group.append(text("dt", label), text("dd", value));
      element.append(group);
    });
  }
  function list(value) {
    if (!Array.isArray(value)) throw new Error("El servidor devolvió un listado no válido.");
    return value;
  }
  function button(label, handler) {
    const node = text("button", label, "text-button");
    node.type = "button";
    node.addEventListener("click", handler);
    return node;
  }
  window.CargaUi = Object.freeze({ text, status, date, badge, details, list, button, tripStatuses, tripStatus, tripEvent, source });
})();
