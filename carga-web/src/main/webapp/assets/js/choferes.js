(function () {
  "use strict";

  const { apiFetch, getSession, isResponsible } = window.CargaApi;
  const session = getSession("frontoffice");
  if (!session || !isResponsible(session.user)) {
    return;
  }

  const rows = document.querySelector("#driverRows");
  const table = document.querySelector("#driverTable");
  const listState = document.querySelector("#listState");
  const pageStatus = document.querySelector("#pageStatus");
  const refreshButton = document.querySelector("#refreshButton");
  const openLinkButton = document.querySelector("#openLinkDriverButton");

  const linkDialog = document.querySelector("#linkDriverDialog");
  const linkForm = document.querySelector("#linkDriverForm");
  const nationalIdInput = document.querySelector("#driverNationalId");
  const linkFormStatus = document.querySelector("#linkFormStatus");
  const demoDriverHint = document.querySelector("#demoDriverHint");

  const unlinkDialog = document.querySelector("#unlinkDriverDialog");
  const unlinkForm = document.querySelector("#unlinkDriverForm");
  const unlinkLabel = document.querySelector("#unlinkDriverLabel");
  const unlinkStatus = document.querySelector("#unlinkStatus");

  let drivers = [];
  let unlinkingDriver = null;
  let busy = false;

  if (demoDriverHint) {
    demoDriverHint.hidden = session.mode !== "demo";
  }

  function setStatus(element, message, type = "") {
    element.textContent = message;
    element.className = `status-message ${type}`;
  }

  function setBusy(target, loading) {
    busy = loading;
    target.querySelectorAll("button, input").forEach((el) => {
      el.disabled = loading;
    });
    target.setAttribute("aria-busy", String(loading));
  }

  function cell(row, value) {
    const td = document.createElement("td");
    td.textContent = value == null || value === "" ? "Sin informar" : String(value);
    row.append(td);
    return td;
  }

  function render() {
    rows.replaceChildren();
    drivers.forEach((driver) => {
      const row = document.createElement("tr");
      cell(row, `#${driver.id}`);
      const docCell = cell(row, driver.nationalId || driver.document || "Registrado");
      docCell.className = "plate-cell";

      const identityCell = cell(row, "");
      const primary = document.createElement("strong");
      primary.textContent = driver.name || driver.email || `Chofer #${driver.id}`;
      identityCell.replaceChildren(primary);
      if (driver.email && driver.name && driver.email !== driver.name) {
        const sub = document.createElement("span");
        sub.className = "cell-detail";
        sub.textContent = driver.email;
        identityCell.append(sub);
      }

      const active = driver.active !== false;
      const badge = document.createElement("span");
      badge.className = `status-badge ${active ? "finished" : "unknown"}`;
      badge.textContent = active ? "Activo" : "Inactivo";
      cell(row, "").replaceChildren(badge);

      const actionsCell = cell(row, "");
      actionsCell.replaceChildren();
      const group = document.createElement("div");
      group.className = "row-actions";
      const unlinkBtn = document.createElement("button");
      unlinkBtn.type = "button";
      unlinkBtn.className = "text-button danger-text";
      unlinkBtn.dataset.action = "unlink";
      unlinkBtn.dataset.id = String(driver.id);
      unlinkBtn.textContent = "Desvincular";
      unlinkBtn.setAttribute("aria-label", `Desvincular ${driver.name || driver.email || driver.id}`);
      group.append(unlinkBtn);
      actionsCell.append(group);

      rows.append(row);
    });

    document.querySelector("#driverCount").textContent = `(${drivers.length})`;
    table.hidden = drivers.length === 0;
    listState.hidden = drivers.length > 0;
    listState.textContent = "Todavía no hay choferes vinculados a tu empresa. Usá Vincular chofer para agregar el primero.";
  }

  async function loadDrivers(successMessage = "") {
    refreshButton.disabled = true;
    openLinkButton.disabled = true;
    table.hidden = true;
    rows.replaceChildren();
    document.querySelector("#driverCount").textContent = "";
    listState.hidden = false;
    listState.textContent = "Cargando choferes…";
    setStatus(pageStatus, successMessage, successMessage ? "success" : "");
    try {
      const response = await apiFetch("/empresa/choferes");
      if (!Array.isArray(response)) {
        throw new Error("El servidor devolvió un listado de choferes no válido.");
      }
      drivers = response;
      render();
    } catch (error) {
      listState.textContent = "No pudimos cargar los choferes. Usá Actualizar para reintentar.";
      setStatus(pageStatus, `${successMessage ? `${successMessage} ` : ""}${error.message}`, "error");
    } finally {
      refreshButton.disabled = false;
      openLinkButton.disabled = false;
    }
  }

  function openLinkModal() {
    linkForm.reset();
    nationalIdInput.setCustomValidity("");
    setStatus(linkFormStatus, "");
    linkDialog.showModal();
    nationalIdInput.focus();
  }

  nationalIdInput.addEventListener("input", () => {
    nationalIdInput.setCustomValidity("");
  });

  linkForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy) {
      return;
    }
    const rawDoc = nationalIdInput.value.trim();
    if (!rawDoc) {
      nationalIdInput.setCustomValidity("Ingresá la cédula del chofer.");
    }
    if (!linkForm.reportValidity()) {
      return;
    }
    setBusy(linkForm, true);
    setStatus(linkFormStatus, "Vinculando chofer…");
    let linkedOk = false;
    try {
      await apiFetch("/empresa/choferes", {
        method: "POST",
        body: JSON.stringify({ nationalId: rawDoc, document: rawDoc })
      });
      linkedOk = true;
      linkDialog.close();
    } catch (error) {
      setStatus(linkFormStatus, error.message, "error");
    } finally {
      setBusy(linkForm, false);
    }
    if (linkedOk) {
      await loadDrivers(`Chofer con documento ${rawDoc} vinculado a tu empresa.`);
    }
  });

  rows.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action='unlink']");
    if (!button) {
      return;
    }
    const targetDriver = drivers.find((d) => String(d.id) === button.dataset.id);
    if (!targetDriver) {
      return;
    }
    unlinkingDriver = targetDriver;
    unlinkLabel.textContent = targetDriver.name || targetDriver.email || `#${targetDriver.id}`;
    setStatus(unlinkStatus, "");
    unlinkDialog.showModal();
  });

  unlinkForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy || !unlinkingDriver) {
      return;
    }
    const label = unlinkingDriver.name || unlinkingDriver.email || `#${unlinkingDriver.id}`;
    setBusy(unlinkForm, true);
    setStatus(unlinkStatus, "Desvinculando chofer…");
    let unlinkedOk = false;
    try {
      await apiFetch(`/empresa/choferes/${encodeURIComponent(unlinkingDriver.id)}`, {
        method: "DELETE"
      });
      unlinkedOk = true;
      unlinkDialog.close();
    } catch (error) {
      setStatus(unlinkStatus, error.message, "error");
    } finally {
      setBusy(unlinkForm, false);
    }
    if (unlinkedOk) {
      await loadDrivers(`Chofer ${label} desvinculado de la empresa.`);
    }
  });

  [linkDialog, unlinkDialog].forEach((dlg) => {
    dlg.addEventListener("cancel", (event) => {
      if (busy) {
        event.preventDefault();
      }
    });
  });

  document.querySelector("#closeLinkDialogButton").addEventListener("click", () => linkDialog.close());
  document.querySelector("#cancelLinkButton").addEventListener("click", () => linkDialog.close());
  document.querySelector("#cancelUnlinkButton").addEventListener("click", () => unlinkDialog.close());
  openLinkButton.addEventListener("click", openLinkModal);
  refreshButton.addEventListener("click", () => loadDrivers());

  loadDrivers();
})();
