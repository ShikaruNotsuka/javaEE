(function () {
  "use strict";

  const { apiFetch, requireResponsible } = window.CargaApi;
  if (!requireResponsible()) {
    return;
  }
  const rows = document.querySelector("#vehicleRows");
  const table = document.querySelector("#vehicleTable");
  const state = document.querySelector("#listState");
  const pageStatus = document.querySelector("#pageStatus");
  const refresh = document.querySelector("#refreshButton");
  const addButton = document.querySelector("#newVehicleButton");
  const dialog = document.querySelector("#vehicleDialog");
  const form = document.querySelector("#vehicleForm");
  const formStatus = document.querySelector("#formStatus");
  const deleteDialog = document.querySelector("#deleteDialog");
  const deleteForm = document.querySelector("#deleteForm");
  const deleteStatus = document.querySelector("#deleteStatus");
  const fields = ["plate", "brand", "model", "weight", "capacity", "permit", "itvExpiresOn", "permitStartOn", "permitExpiresOn"];
  const numberFormat = new Intl.NumberFormat("es-UY", { maximumFractionDigits: 2 });
  const dateFormat = new Intl.DateTimeFormat("es-UY");
  let vehicles = [];
  let editingId = null;
  let deletingVehicle = null;
  let busy = false;

  function setStatus(element, message, type = "") {
    element.textContent = message;
    element.className = `status-message ${type}`;
  }

  function today() {
    const parts = new Intl.DateTimeFormat("en", { timeZone: "America/Montevideo", year: "numeric", month: "2-digit", day: "2-digit" }).formatToParts(new Date());
    const value = (type) => parts.find((part) => part.type === type).value;
    return `${value("year")}-${value("month")}-${value("day")}`;
  }

  function cell(row, value) {
    const element = document.createElement("td");
    element.textContent = value == null || value === "" ? "Sin información" : value;
    row.append(element);
    return element;
  }

  function dateCell(row, value) {
    const date = typeof value === "string" && /^\d{4}-\d{2}-\d{2}$/.test(value)
      ? new Date(`${value}T12:00:00`) : null;
    const element = cell(row, date && !Number.isNaN(date.getTime()) ? dateFormat.format(date) : "Sin fecha");
    if (date && value < today()) {
      const warning = document.createElement("span");
      warning.className = "cell-detail expired-label";
      warning.textContent = "Vencido";
      element.append(warning);
    }
  }

  function render() {
    rows.replaceChildren();
    vehicles.forEach((vehicle) => {
      const row = document.createElement("tr");
      cell(row, vehicle.plate).className = "plate-cell";
      cell(row, `${vehicle.brand || ""} ${vehicle.model || ""}`.trim());
      cell(row, vehicle.weight == null ? null : numberFormat.format(vehicle.weight));
      cell(row, vehicle.capacity == null ? null : numberFormat.format(vehicle.capacity));
      cell(row, vehicle.permit);
      dateCell(row, vehicle.itvExpiresOn);
      dateCell(row, vehicle.permitExpiresOn);
      const actions = cell(row, "");
      actions.replaceChildren();
      const group = document.createElement("div");
      group.className = "row-actions";
      [["edit", "Editar"], ["delete", "Dar de baja"]].forEach(([action, label]) => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = action === "delete" ? "text-button danger-text" : "text-button";
        button.dataset.action = action;
        button.dataset.id = String(vehicle.id);
        button.textContent = label;
        button.setAttribute("aria-label", `${label} ${vehicle.plate}`);
        group.append(button);
      });
      actions.append(group);
      rows.append(row);
    });
    document.querySelector("#vehicleCount").textContent = `(${vehicles.length})`;
    table.hidden = vehicles.length === 0;
    state.hidden = vehicles.length > 0;
    state.textContent = "Todavía no hay vehículos. Agregá el primero para comenzar.";
  }

  async function loadVehicles(message = "") {
    refresh.disabled = true;
    addButton.disabled = true;
    table.hidden = true;
    rows.replaceChildren();
    document.querySelector("#vehicleCount").textContent = "";
    state.hidden = false;
    state.textContent = "Cargando vehículos…";
    setStatus(pageStatus, message, message ? "success" : "");
    try {
      const response = await apiFetch("/empresa/vehiculos");
      if (!Array.isArray(response)) {
        throw new Error("El servidor devolvió un listado de vehículos no válido.");
      }
      vehicles = response;
      render();
    } catch (error) {
      state.textContent = "No pudimos cargar los vehículos. Usá Actualizar para reintentar.";
      setStatus(pageStatus, `${message ? `${message} ` : ""}${error.message}`, "error");
    } finally {
      refresh.disabled = false;
      addButton.disabled = false;
    }
  }

  function openVehicle(vehicle = null) {
    form.reset();
    editingId = vehicle ? vehicle.id : null;
    fields.forEach((name) => {
      const input = form.elements.namedItem(name);
      input.setCustomValidity("");
      input.value = vehicle && vehicle[name] != null ? vehicle[name] : "";
    });
    ["itvExpiresOn", "permitExpiresOn"].forEach((name) => {
      const input = form.elements.namedItem(name);
      input.min = vehicle ? "" : today();
      input.max = "9999-12-31";
    });
    document.querySelector("#vehicleFormTitle").textContent = vehicle ? "Editar vehículo" : "Agregar vehículo";
    setStatus(formStatus, "");
    dialog.showModal();
    form.elements.namedItem("plate").focus();
  }

  function setBusy(target, loading) {
    busy = loading;
    target.querySelectorAll("button, input").forEach((element) => {
      element.disabled = loading;
    });
    target.setAttribute("aria-busy", String(loading));
  }

  function payloadFromForm() {
    const payload = {};
    fields.forEach((name) => {
      const input = form.elements.namedItem(name);
      input.setCustomValidity("");
      const value = input.value.trim();
      if (!value && name === "permitStartOn") {
        return;
      }
      if (!value) {
        input.setCustomValidity("Completá este campo.");
      }
      if (["weight", "capacity"].includes(name)) {
        const number = Number(value);
        if (!Number.isFinite(number) || number <= 0) {
          input.setCustomValidity("Ingresá un número mayor que cero.");
        }
        payload[name] = number;
      } else {
        payload[name] = name === "plate" ? value.toUpperCase() : value;
      }
    });
    const permitStart = payload.permitStartOn || (editingId === null ? today() : null);
    if (permitStart && payload.permitExpiresOn < permitStart) {
      form.elements.namedItem("permitExpiresOn").setCustomValidity("El permiso no puede vencer antes de su inicio.");
    }
    return payload;
  }

  form.addEventListener("input", (event) => {
    if (event.target instanceof HTMLInputElement) {
      fields.forEach((name) => form.elements.namedItem(name).setCustomValidity(""));
    }
  });
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy) {
      return;
    }
    const payload = payloadFromForm();
    if (!form.reportValidity()) {
      return;
    }
    const editing = editingId !== null;
    const path = editing ? `/empresa/vehiculos/${encodeURIComponent(editingId)}` : "/empresa/vehiculos";
    setBusy(form, true);
    setStatus(formStatus, "Guardando vehículo…");
    let saved = false;
    try {
      await apiFetch(path, { method: editing ? "PUT" : "POST", body: JSON.stringify(payload) });
      saved = true;
      dialog.close();
    } catch (error) {
      setStatus(formStatus, error.message, "error");
    } finally {
      setBusy(form, false);
    }
    if (saved) {
      await loadVehicles(editing ? "Vehículo actualizado." : "Vehículo agregado.");
    }
  });

  rows.addEventListener("click", (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) {
      return;
    }
    const vehicle = vehicles.find((entry) => String(entry.id) === button.dataset.id);
    if (!vehicle) {
      return;
    }
    if (button.dataset.action === "edit") {
      openVehicle(vehicle);
    } else {
      deletingVehicle = vehicle;
      document.querySelector("#deletePlate").textContent = vehicle.plate;
      setStatus(deleteStatus, "");
      deleteDialog.showModal();
    }
  });

  deleteForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy || !deletingVehicle) {
      return;
    }
    setBusy(deleteForm, true);
    setStatus(deleteStatus, "Dando de baja vehículo…");
    let deleted = false;
    try {
      await apiFetch(`/empresa/vehiculos/${encodeURIComponent(deletingVehicle.id)}`, { method: "DELETE" });
      deleted = true;
      deleteDialog.close();
    } catch (error) {
      setStatus(deleteStatus, error.message, "error");
    } finally {
      setBusy(deleteForm, false);
    }
    if (deleted) {
      await loadVehicles("Vehículo dado de baja.");
    }
  });

  [dialog, deleteDialog].forEach((element) => {
    element.addEventListener("cancel", (event) => {
      if (busy) {
        event.preventDefault();
      }
    });
  });
  document.querySelector("#closeVehicleButton").addEventListener("click", () => dialog.close());
  document.querySelector("#cancelVehicleButton").addEventListener("click", () => dialog.close());
  document.querySelector("#cancelDeleteButton").addEventListener("click", () => deleteDialog.close());
  addButton.addEventListener("click", () => openVehicle());
  refresh.addEventListener("click", () => loadVehicles());
  loadVehicles();
})();
