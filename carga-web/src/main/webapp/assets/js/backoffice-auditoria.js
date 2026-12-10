(function () {
  "use strict";

  const { apiFetch, getSession, isAdministrator } = window.CargaApi;
  const session = getSession("backoffice");
  if (!session || !isAdministrator(session.user)) {
    return;
  }

  const rows = document.querySelector("#auditRows");
  const table = document.querySelector("#auditTable");
  const listState = document.querySelector("#listState");
  const pageStatus = document.querySelector("#pageStatus");
  const refreshButton = document.querySelector("#refreshAuditButton");
  const filterForm = document.querySelector("#filterAuditForm");
  const dateFormat = new Intl.DateTimeFormat("es-UY", {
    timeZone: "America/Montevideo",
    day: "2-digit", month: "2-digit", year: "numeric",
    hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23"
  });
  const actionLabels = {
    USER_CREATED: "Usuario creado",
    USER_ACTIVATED: "Usuario activado",
    USER_DEACTIVATED: "Usuario desactivado",
    ROLE_ASSIGNED: "Rol asignado",
    ROLE_REMOVED: "Rol quitado",
    CREATE_COMPANY_APPLICATION: "Solicitud de empresa creada",
    APPROVE_COMPANY_APPLICATION: "Solicitud de empresa aprobada",
    REJECT_COMPANY_APPLICATION: "Solicitud de empresa rechazada",
    CREATE_COMPANY: "Empresa creada",
    UPDATE_COMPANY: "Empresa modificada",
    DEACTIVATE_COMPANY: "Empresa desactivada",
    LINK_DRIVER: "Chofer vinculado",
    UNLINK_DRIVER: "Chofer desvinculado",
    PARAMETER_UPDATED: "Parámetro de fiscalización actualizado"
  };
  const entityLabels = {
    USER: "Usuario",
    APP_USER: "Usuario",
    COMPANY_APPLICATION: "Solicitud de empresa",
    COMPANY: "Empresa",
    INSPECTION_PARAMETER: "Parámetro de fiscalización"
  };
  const roleLabels = {
    ADMINISTRATOR: "Administrador",
    AUTHORITY: "Autoridad",
    OFFICIAL: "Funcionario",
    RESPONSIBLE: "Responsable",
    DRIVER: "Chofer"
  };
  const parameterLabels = {
    OVERWEIGHT_TOLERANCE_KG: "exceso de carga",
    DEFENSE_PERIOD_DAYS: "plazo de descargo",
    ROUTE_DEVIATION_TOLERANCE_KM: "desvío de ruta"
  };

  function formatDetails(details) {
    if (!details) return details;
    return String(details)
      .replace(/\(cedula\s/gi, "(cédula ")
      .replace(/^(Parámetro\s+)(OVERWEIGHT_TOLERANCE_KG|DEFENSE_PERIOD_DAYS|ROUTE_DEVIATION_TOLERANCE_KM)\b/, (_, prefix, key) => prefix + parameterLabels[key])
      .replace(/^(Solicitud para RUT\s+\S+\s+resuelta como\s+)(APPROVED|ACCEPTED|REJECTED)\b/, (_, prefix, state) => prefix + (state === "REJECTED" ? "rechazada" : "aprobada"))
      .replace(/\b(roles?\s*:\s*|rol\s+)((?:ADMINISTRATOR|AUTHORITY|OFFICIAL|RESPONSIBLE|DRIVER)(?:\s*,\s*(?:ADMINISTRATOR|AUTHORITY|OFFICIAL|RESPONSIBLE|DRIVER))*)\b/gi,
        (_, prefix, roles) => prefix + roles.split(/\s*,\s*/).map((role) => roleLabels[role.toUpperCase()] || role).join(", "));
  }

  function formatDate(value) {
    if (value == null || value === "") return "—";
    const raw = String(value).trim();
    if (!raw) return "—";
    const numeric = /^-?\d+(?:\.\d+)?$/.test(raw);
    const timestamp = numeric ? Number(raw) : null;
    const date = numeric
      ? new Date(Math.abs(timestamp) < 1e12 ? timestamp * 1000 : timestamp)
      : new Date(raw);
    return Number.isNaN(date.getTime()) ? "Fecha no disponible" : dateFormat.format(date);
  }

  function cell(row, value) {
    const td = document.createElement("td");
    td.textContent = value == null || value === "" ? "—" : String(value);
    row.append(td);
    return td;
  }

  function render(logs) {
    rows.replaceChildren();
    logs.forEach((log) => {
      const tr = document.createElement("tr");
      cell(tr, `#${log.id}`);
      cell(tr, formatDate(log.performedAt));
      cell(tr, actionLabels[log.action] || (log.action ? "Acción desconocida" : "" )).className = "plate-cell";
      const entity = entityLabels[log.entityType] || (log.entityType ? "Entidad desconocida" : "");
      cell(tr, `${entity}${log.entityId != null ? ` #${log.entityId}` : ""}`);
      cell(tr, log.performedBy);
      cell(tr, formatDetails(log.details));
      rows.append(tr);
    });
    document.querySelector("#auditCount").textContent = `(${logs.length})`;
    table.hidden = logs.length === 0;
    listState.hidden = logs.length > 0;
    listState.textContent = "No hay eventos de auditoría que coincidan con el filtro.";
  }

  async function loadAudit() {
    refreshButton.disabled = true;
    pageStatus.textContent = "";
    const params = new URLSearchParams();
    const entityType = document.querySelector("#auditEntityType").value;
    const q = document.querySelector("#auditQuery").value.trim();
    if (entityType) params.set("entityType", entityType);
    if (q) params.set("q", q);
    const qs = params.toString();

    try {
      const logs = await apiFetch(`/admin/auditoria${qs ? `?${qs}` : ""}`, { scope: "backoffice" });
      render(Array.isArray(logs) ? logs : []);
    } catch (error) {
      pageStatus.textContent = error.message;
      pageStatus.className = "status-message error";
    } finally {
      refreshButton.disabled = false;
    }
  }

  filterForm.addEventListener("change", loadAudit);
  filterForm.addEventListener("input", loadAudit);
  refreshButton.addEventListener("click", loadAudit);
  loadAudit();
})();
