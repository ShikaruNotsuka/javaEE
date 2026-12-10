(function () {
  "use strict";

  const { apiFetch, getSession, isOfficial } = window.CargaApi;
  const session = getSession("frontoffice");
  if (!session || !isOfficial(session.user)) {
    return;
  }

  const appRows = document.querySelector("#applicationRows");
  const appTable = document.querySelector("#applicationsTable");
  const appState = document.querySelector("#applicationsState");
  const compRows = document.querySelector("#companyRows");
  const compTable = document.querySelector("#companiesTable");
  const compState = document.querySelector("#companiesState");
  const pageStatus = document.querySelector("#pageStatus");
  const statusFilter = document.querySelector("#statusFilter");
  const refreshButton = document.querySelector("#refreshOfficialButton");

  const rejectDialog = document.querySelector("#rejectDialog");
  const rejectForm = document.querySelector("#rejectForm");
  const rejectLabel = document.querySelector("#rejectCompanyLabel");
  const rejectReasonInput = document.querySelector("#rejectionReasonInput");
  const rejectStatus = document.querySelector("#rejectStatus");

  const companiesStatus = document.querySelector("#companiesStatus");
  const companyDialog = document.querySelector("#companyDialog");
  const companyForm = document.querySelector("#companyForm");
  const companyDialogTitle = document.querySelector("#companyDialogTitle");
  const companyDialogHint = document.querySelector("#companyDialogHint");
  const companyFormStatus = document.querySelector("#companyFormStatus");
  const rutInput = document.querySelector("#companyRutInput");
  const legalNameInput = document.querySelector("#companyLegalNameInput");
  const commercialNameInput = document.querySelector("#companyCommercialNameInput");
  const addressInput = document.querySelector("#companyAddressInput");
  const responsibleField = document.querySelector("#responsibleField");
  const responsibleInput = document.querySelector("#companyResponsibleInput");
  const deactivateDialog = document.querySelector("#deactivateDialog");
  const deactivateForm = document.querySelector("#deactivateForm");
  const deactivateLabel = document.querySelector("#deactivateCompanyLabel");
  const deactivateReasonInput = document.querySelector("#deactivateReasonInput");
  const deactivateStatus = document.querySelector("#deactivateStatus");
  const inspectionDialog = document.querySelector("#inspectionDialog");
  const inspectionRows = document.querySelector("#inspectionRows");
  const inspectionTable = document.querySelector("#inspectionTable");
  const inspectionState = document.querySelector("#inspectionState");

  const caseTypeLabels = {
    OVERWEIGHT: "Exceso de carga",
    EXCESS_WEIGHT: "Exceso de carga",
    EXPIRED_PERMIT: "Sin habilitación (ITV vencida)",
    UNDECLARED_TRIP: "Viaje sin guía",
    ROUTE_DEVIATION: "Desvío de ruta"
  };
  const caseStatusLabels = {
    DETECTED: "Detectado",
    NOTIFIED: "Notificado",
    IN_RESPONSE_PERIOD: "Descargo en proceso",
    CONFIRMED: "Confirmado",
    DISMISSED: "Desestimado"
  };

  let applications = [];
  let rejectingApp = null;
  let companies = [];
  let editingCompany = null;
  let deactivatingCompany = null;

  function setStatus(element, message, type = "") {
    element.textContent = message;
    element.className = `status-message ${type}`;
  }

  function cell(row, value) {
    const td = document.createElement("td");
    td.textContent = value == null || value === "" ? "—" : String(value);
    row.append(td);
    return td;
  }

  function renderApplications() {
    appRows.replaceChildren();
    applications.forEach((app) => {
      const tr = document.createElement("tr");
      cell(tr, `#${app.id}`);
      cell(tr, app.rut).className = "plate-cell";

      const nameTd = cell(tr, "");
      const legal = document.createElement("strong");
      legal.textContent = app.legalName || "—";
      nameTd.replaceChildren(legal);
      if (app.commercialName && app.commercialName !== app.legalName) {
        const comm = document.createElement("span");
        comm.className = "cell-detail";
        comm.textContent = app.commercialName;
        nameTd.append(comm);
      }

      cell(tr, app.address);

      // CU-12 paso 5: quién pidió la empresa.
      const applicantTd = cell(tr, app.applicantEmail);
      if (app.applicantNationalId) {
        const nationalId = document.createElement("span");
        nationalId.className = "cell-detail";
        nationalId.textContent = `CI ${app.applicantNationalId}`;
        applicantTd.append(nationalId);
      }

      const statusTd = cell(tr, "");
      const badge = document.createElement("span");
      const st = String(app.status || "PENDING").toUpperCase();
      badge.className = `status-badge ${["APPROVED", "ACCEPTED"].includes(st) ? "finished" : st === "PENDING" ? "in-progress" : "unknown"}`;
      badge.textContent = ["APPROVED", "ACCEPTED"].includes(st) ? "Aprobada" : st === "PENDING" ? "Pendiente" : st === "REJECTED" ? "Rechazada" : "Estado desconocido";
      statusTd.replaceChildren(badge);
      if (app.rejectionReason) {
        const reason = document.createElement("span");
        reason.className = "cell-detail expired-label";
        reason.textContent = `Motivo: ${app.rejectionReason}`;
        statusTd.append(reason);
      }

      const actionsTd = cell(tr, "");
      actionsTd.replaceChildren();
      if (st === "PENDING") {
        const group = document.createElement("div");
        group.className = "row-actions";
        const approveBtn = document.createElement("button");
        approveBtn.type = "button";
        approveBtn.className = "text-button";
        approveBtn.dataset.action = "approve";
        approveBtn.dataset.id = String(app.id);
        approveBtn.textContent = "Aprobar";

        const rejectBtn = document.createElement("button");
        rejectBtn.type = "button";
        rejectBtn.className = "text-button danger-text";
        rejectBtn.dataset.action = "reject";
        rejectBtn.dataset.id = String(app.id);
        rejectBtn.textContent = "Rechazar";

        group.append(approveBtn, rejectBtn);
        actionsTd.append(group);
      } else {
        actionsTd.textContent = "Resuelta";
      }

      appRows.append(tr);
    });

    document.querySelector("#applicationCount").textContent = `(${applications.length})`;
    appTable.hidden = applications.length === 0;
    appState.hidden = applications.length > 0;
    appState.textContent = "No hay solicitudes de empresa para el filtro seleccionado.";
  }

  function actionButton(action, id, label, extraClass = "") {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `text-button ${extraClass}`.trim();
    button.dataset.action = action;
    button.dataset.id = String(id);
    button.textContent = label;
    return button;
  }

  // CU-20 paso 2: todas las empresas, activas y dadas de baja.
  function renderCompanies() {
    compRows.replaceChildren();
    companies.forEach((c) => {
      const tr = document.createElement("tr");
      cell(tr, c.rut || c.registrationNumber).className = "plate-cell";

      const nameTd = cell(tr, "");
      const legal = document.createElement("strong");
      legal.textContent = c.legalName || "—";
      nameTd.replaceChildren(legal);
      const commercial = c.commercialName || c.tradeName;
      if (commercial && commercial !== c.legalName) {
        const comm = document.createElement("span");
        comm.className = "cell-detail";
        comm.textContent = commercial;
        nameTd.append(comm);
      }

      cell(tr, c.address);

      const responsibleTd = cell(tr, c.responsibleEmail);
      if (c.responsibleNationalId) {
        const nationalId = document.createElement("span");
        nationalId.className = "cell-detail";
        nationalId.textContent = `CI ${c.responsibleNationalId}`;
        responsibleTd.append(nationalId);
      }

      const active = c.active !== false;
      const badge = document.createElement("span");
      badge.className = `status-badge ${active ? "finished" : "unknown"}`;
      badge.textContent = active ? "Activa" : "Dada de baja";
      cell(tr, "").replaceChildren(badge);

      const actionsTd = cell(tr, "");
      const group = document.createElement("div");
      group.className = "row-actions";
      if (active) {
        group.append(actionButton("edit", c.id, "Modificar"));
      }
      group.append(actionButton("inspections", c.id, "Ver fiscalización"));
      if (active) {
        group.append(actionButton("deactivate", c.id, "Dar de baja", "danger-text"));
      }
      actionsTd.replaceChildren(group);

      compRows.append(tr);
    });
    document.querySelector("#companyCount").textContent = `(${companies.length})`;
    compTable.hidden = companies.length === 0;
    compState.hidden = companies.length > 0;
    compState.textContent = "Todavía no hay empresas registradas.";
  }

  function companyLabel(c) {
    return `${c.legalName} (RUT ${c.rut || c.registrationNumber})`;
  }

  // CU-20 2.A (company null) y 2.B (company a modificar)
  function openCompanyDialog(company) {
    editingCompany = company;
    companyForm.reset();
    setStatus(companyFormStatus, "");
    const editing = Boolean(company);
    companyDialogTitle.textContent = editing ? "Modificar empresa" : "Agregar empresa";
    companyDialogHint.textContent = editing
      ? "El RUT no se puede modificar."
      : "La empresa queda activa y el usuario indicado pasa a ser su responsable.";
    rutInput.disabled = editing;
    responsibleField.hidden = editing;
    responsibleInput.disabled = editing;
    if (editing) {
      rutInput.value = company.rut || company.registrationNumber || "";
      legalNameInput.value = company.legalName || "";
      const commercial = company.commercialName || company.tradeName || "";
      commercialNameInput.value = commercial === company.legalName ? "" : commercial;
      addressInput.value = company.address || "";
    }
    companyDialog.showModal();
    (editing ? legalNameInput : rutInput).focus();
  }

  // CU-20 2.D
  async function openInspections(company) {
    document.querySelector("#inspectionCompanyLabel").textContent = companyLabel(company);
    inspectionRows.replaceChildren();
    inspectionTable.hidden = true;
    inspectionState.hidden = false;
    inspectionState.textContent = "Cargando casos…";
    inspectionDialog.showModal();
    try {
      const cases = await apiFetch(`/company-applications/companies/${company.id}/inspection-cases`);
      const list = Array.isArray(cases) ? cases : [];
      list.forEach((c) => {
        const tr = document.createElement("tr");
        cell(tr, window.CargaApi.formatDateTime(c.originatedAt));
        cell(tr, caseTypeLabels[c.caseType] || "Tipo desconocido");
        cell(tr, c.licensePlate).className = "plate-cell";
        cell(tr, c.tripId ? `#${c.tripId}` : null);
        cell(tr, caseStatusLabels[c.status] || "Estado desconocido");
        inspectionRows.append(tr);
      });
      inspectionTable.hidden = list.length === 0;
      inspectionState.hidden = list.length > 0;
      inspectionState.textContent = "La empresa no tiene casos de fiscalización.";
    } catch (error) {
      inspectionState.textContent = error.message;
    }
  }

  // CU-12 FA3 y FA4: la solicitud ya fue resuelta o el solicitante ya tiene empresa.
  // Se vuelve a cargar la lista y se deja el mensaje del servidor a la vista.
  async function showConflict(error, element) {
    if (error.status === 409) {
      await loadAll();
    }
    setStatus(element, error.message, "error");
  }

  async function loadAll(message = "") {
    refreshButton.disabled = true;
    setStatus(pageStatus, message, message ? "success" : "");
    const st = statusFilter.value;
    const qs = st ? `?status=${encodeURIComponent(st)}` : "";
    try {
      const [apps, comps] = await Promise.all([
        apiFetch(`/company-applications${qs}`),
        apiFetch("/company-applications/companies")
      ]);
      applications = Array.isArray(apps) ? apps : [];
      renderApplications();
      companies = Array.isArray(comps) ? comps : [];
      renderCompanies();
      if (typeof window.CargaRefreshOfficialDemo === "function") window.CargaRefreshOfficialDemo();
    } catch (error) {
      setStatus(pageStatus, error.message, "error");
    } finally {
      refreshButton.disabled = false;
    }
  }

  appRows.addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;
    const target = applications.find((a) => String(a.id) === button.dataset.id);
    if (!target) return;

    if (button.dataset.action === "approve") {
      button.disabled = true;
      try {
        await apiFetch(`/company-applications/${target.id}/review`, {
          method: "PUT",
          body: JSON.stringify({ status: "APPROVED" })
        });
        await loadAll(`Solicitud de ${target.legalName} (RUT ${target.rut}) aprobada y empresa creada.`);
      } catch (error) {
        await showConflict(error, pageStatus);
        button.disabled = false;
      }
    } else if (button.dataset.action === "reject") {
      rejectingApp = target;
      rejectForm.reset();
      rejectLabel.textContent = `${target.legalName} (RUT ${target.rut})`;
      setStatus(rejectStatus, "");
      rejectDialog.showModal();
      rejectReasonInput.focus();
    }
  });

  rejectForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!rejectingApp || !rejectForm.reportValidity()) return;
    const reason = rejectReasonInput.value.trim();
    if (!reason) {
      // CU-12 FA2: un motivo con solo espacios no cuenta.
      setStatus(rejectStatus, "El motivo de rechazo es obligatorio.", "error");
      rejectReasonInput.focus();
      return;
    }
    setStatus(rejectStatus, "Rechazando solicitud…");
    try {
      await apiFetch(`/company-applications/${rejectingApp.id}/review`, {
        method: "PUT",
        body: JSON.stringify({ status: "REJECTED", rejectionReason: reason })
      });
      rejectDialog.close();
      await loadAll(`Solicitud de ${rejectingApp.legalName} rechazada.`);
    } catch (error) {
      if (error.status === 409) {
        rejectDialog.close();
        await showConflict(error, pageStatus);
      } else {
        setStatus(rejectStatus, error.message, "error");
      }
    }
  });

  compRows.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;
    const target = companies.find((c) => String(c.id) === button.dataset.id);
    if (!target) return;
    setStatus(companiesStatus, "");
    if (button.dataset.action === "edit") {
      openCompanyDialog(target);
    } else if (button.dataset.action === "inspections") {
      openInspections(target);
    } else if (button.dataset.action === "deactivate") {
      deactivatingCompany = target;
      deactivateForm.reset();
      deactivateLabel.textContent = companyLabel(target);
      setStatus(deactivateStatus, "");
      deactivateDialog.showModal();
      deactivateReasonInput.focus();
    }
  });

  companyForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    const value = (input) => input.value.trim();
    const editing = Boolean(editingCompany);
    // CU-20 2.A.5.a y 2.B.4.a: datos obligatorios
    const missing = [
      [rutInput, "el RUT"],
      [legalNameInput, "la razón social"],
      [addressInput, "la dirección"],
      [responsibleInput, "la cédula del responsable"]
    ].find(([input]) => !input.disabled && !value(input));
    if (missing) {
      setStatus(companyFormStatus, `Falta ${missing[1]}.`, "error");
      missing[0].focus();
      return;
    }
    const saveButton = document.querySelector("#saveCompanyButton");
    saveButton.disabled = true;
    setStatus(companyFormStatus, editing ? "Guardando cambios…" : "Creando empresa…");
    const legalName = value(legalNameInput);
    const commercialName = value(commercialNameInput) || null;
    try {
      if (editing) {
        await apiFetch(`/company-applications/companies/${editingCompany.id}`, {
          method: "PUT",
          body: JSON.stringify({ legalName, commercialName, address: value(addressInput) })
        });
      } else {
        await apiFetch("/company-applications/companies", {
          method: "POST",
          body: JSON.stringify({
            rut: value(rutInput),
            legalName,
            commercialName,
            address: value(addressInput),
            responsibleNationalId: value(responsibleInput)
          })
        });
      }
      companyDialog.close();
      await loadAll();
      setStatus(companiesStatus, editing
        ? `Empresa ${legalName} modificada.`
        : `Empresa ${legalName} creada y activa.`, "success");
    } catch (error) {
      setStatus(companyFormStatus, error.message, "error");
    } finally {
      saveButton.disabled = false;
    }
  });

  deactivateForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!deactivatingCompany) return;
    const reason = deactivateReasonInput.value.trim();
    if (!reason) {
      setStatus(deactivateStatus, "El motivo de la baja es obligatorio.", "error");
      deactivateReasonInput.focus();
      return;
    }
    setStatus(deactivateStatus, "Dando de baja…");
    try {
      await apiFetch(`/company-applications/companies/${deactivatingCompany.id}/deactivate`, {
        method: "POST",
        body: JSON.stringify({ reason })
      });
      deactivateDialog.close();
      await loadAll();
      setStatus(companiesStatus, `Empresa ${companyLabel(deactivatingCompany)} dada de baja.`, "success");
    } catch (error) {
      // 2.C.3.a y 2.C.3.b: viajes sin terminar o ya dada de baja
      setStatus(deactivateStatus, error.message, "error");
      if (error.status === 409) {
        loadAll();
      }
    }
  });

  document.querySelector("#addCompanyButton").addEventListener("click", () => openCompanyDialog(null));
  document.querySelector("#cancelCompanyButton").addEventListener("click", () => companyDialog.close());
  document.querySelector("#cancelDeactivateButton").addEventListener("click", () => deactivateDialog.close());
  document.querySelector("#closeInspectionButton").addEventListener("click", () => inspectionDialog.close());
  document.querySelector("#cancelRejectButton").addEventListener("click", () => rejectDialog.close());
  statusFilter.addEventListener("change", () => loadAll());
  refreshButton.addEventListener("click", () => loadAll());

  loadAll();
})();
