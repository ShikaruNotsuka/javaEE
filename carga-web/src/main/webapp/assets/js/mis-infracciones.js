(function () {
  "use strict";
  const api = window.CargaApi, ui = window.CargaUi;
  const session = api.getSession("frontoffice");
  if (!session || !api.isResponsible(session.user)) return;
  const rows = document.getElementById("caseRows"), empty = document.getElementById("casesEmpty");
  const status = document.getElementById("pageStatus"), detail = document.getElementById("detail");
  const form = document.getElementById("defenseForm"), content = document.getElementById("defenseContent");
  let selected = null;
  // Mismos textos que la bandeja del funcionario (infracciones.js).
  const CASE_TYPE_LABELS = {
    OVERWEIGHT: "Exceso de carga",
    EXCESS_WEIGHT: "Exceso de carga",
    EXPIRED_PERMIT: "Sin habilitación / ITV vencida",
    UNDECLARED_TRIP: "Viaje sin guía",
    ROUTE_DEVIATION: "Desvío de ruta"
  };
  const STATUS_LABELS = {
    DETECTED: "Detectado",
    NOTIFIED: "Notificado",
    IN_RESPONSE_PERIOD: "Descargo en proceso",
    CONFIRMED: "Confirmado",
    DISMISSED: "Desestimado"
  };
  const caseType = value => CASE_TYPE_LABELS[value] || (value ? "Tipo desconocido" : "—");
  const caseStatus = value => STATUS_LABELS[value] || (value ? "Estado desconocido" : "—");
  const date = value => value == null ? "Sin plazo" : ui.date(value);
  async function open(id) {
    try {
      selected = await api.apiFetch(`/inspection-cases/${id}`, {scope: "frontoffice", requiredRole: "RESPONSIBLE"});
      document.getElementById("detailTitle").textContent = `Caso #${selected.id}`;
      ui.details(document.getElementById("detailGrid"), [
        ["Vehículo", selected.licensePlate], ["Tipo", caseType(selected.caseType)], ["Estado", caseStatus(selected.status)],
        ["Evidencia", selected.evidence], ["Plazo", date(selected.deadlineAt)],
        ["Descargo presentado", selected.defenseContent || "Todavía no presentado"],
        ["Fecha de presentación", selected.defenseSubmittedAt ? date(selected.defenseSubmittedAt) : "—"],
        ["Resolución", selected.resolution?.grounds || "Sin resolución"]
      ]);
      const due = api.parseDateTime(selected.deadlineAt)?.getTime();
      form.hidden = !!selected.defenseContent || !Number.isFinite(due) || due < Date.now() || ["CONFIRMED", "DISMISSED"].includes(selected.status);
      content.value = "";
      detail.hidden = false;
    } catch (e) { ui.status(status, e.message || "No se pudo cargar el caso.", "error"); }
  }
  async function load() {
    try {
      const cases = await api.apiFetch("/inspection-cases", {scope: "frontoffice", requiredRole: "RESPONSIBLE"});
      rows.replaceChildren();
      empty.hidden = cases.length > 0;
      empty.textContent = "No hay casos para tu empresa.";
      cases.forEach(c => {
        const row = document.createElement("tr"), action = document.createElement("td");
        action.append(ui.button("Ver caso", () => open(c.id)));
        row.append(ui.text("td", `#${c.id}`), ui.text("td", c.licensePlate), ui.text("td", caseType(c.caseType)), ui.text("td", caseStatus(c.status)), ui.text("td", date(c.deadlineAt)), action);
        rows.append(row);
      });
    } catch (e) { empty.textContent = "No se pudieron cargar los casos."; ui.status(status, e.message, "error"); }
  }
  form.addEventListener("submit", async event => {
    event.preventDefault();
    const text = content.value.trim();
    if (!text || !selected) return;
    const button = document.getElementById("submitDefense"); button.disabled = true;
    try {
      await api.apiFetch(`/inspection-cases/${selected.id}/defense`, {method: "POST", body: JSON.stringify({content: text}), scope: "frontoffice", requiredRole: "RESPONSIBLE"});
      await open(selected.id); await load(); ui.status(status, "Descargo presentado correctamente.", "success");
    } catch (e) { ui.status(status, e.message || "No se pudo presentar el descargo.", "error"); }
    finally { button.disabled = false; }
  });
  load();
})();
