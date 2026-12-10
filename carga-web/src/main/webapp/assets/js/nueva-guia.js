(function () {
  "use strict";

  const { apiFetch, requireResponsible } = window.CargaApi;
  if (!requireResponsible()) return;

  const form = document.querySelector("#tripForm");
  const status = document.querySelector("#tripStatus");
  const optionsStatus = document.querySelector("#optionsStatus");
  const retry = document.querySelector("#retryOptionsButton");
  const submit = document.querySelector("#createTripButton");
  const input = (name) => form.elements.namedItem(name);
  let vehicles = [];
  let drivers = [];
  let ready = false;
  let busy = false;
  let created = false;

  function today() {
    const parts = new Intl.DateTimeFormat("en", { timeZone: "America/Montevideo", year: "numeric", month: "2-digit", day: "2-digit" }).formatToParts(new Date());
    const value = (type) => parts.find((part) => part.type === type).value;
    return `${value("year")}-${value("month")}-${value("day")}`;
  }

  function showStatus(element, message, type = "") {
    element.textContent = message;
    element.className = `status-message ${type}`;
  }

  function setBusy(value) {
    busy = value;
    form.querySelectorAll("input, select").forEach((field) => { field.disabled = busy || created; });
    input("vehicleId").disabled = busy || created || !ready;
    input("driverId").disabled = busy || created || !ready;
    submit.disabled = busy || created || !ready;
    retry.disabled = busy || created;
    form.setAttribute("aria-busy", String(busy));
  }

  function updatePreview() {
    const text = (name) => input(name).value.trim() || "Sin indicar";
    const selected = (name) => input(name).value ? input(name).selectedOptions[0]?.textContent : "Sin seleccionar";
    document.querySelector("#previewRoute").textContent = `${text("origin")} → ${text("destination")}`;
    document.querySelector("#previewIndustry").textContent = text("clientIndustry");
    document.querySelector("#previewVolume").textContent = input("cargoVolume").value ? `${input("cargoVolume").value} m³` : "Sin indicar";
    document.querySelector("#previewDate").textContent = input("guideAt").value
      ? window.CargaApi.formatDateTime(input("guideAt").value) : "Sin indicar";
    document.querySelector("#previewVehicle").textContent = selected("vehicleId");
    document.querySelector("#previewDriver").textContent = selected("driverId");
  }

  function populate(name, entries, label) {
    const select = input(name);
    const previous = select.value;
    const placeholder = document.createElement("option");
    placeholder.value = "";
    placeholder.textContent = entries.length ? "Seleccioná una opción" : "No hay opciones disponibles";
    select.replaceChildren(placeholder);
    entries.forEach((entry) => {
      const option = document.createElement("option");
      option.value = String(entry.id);
      option.textContent = label(entry);
      select.append(option);
    });
    if (entries.some((entry) => String(entry.id) === previous)) select.value = previous;
  }

  async function loadOptions() {
    if (busy || created) return;
    ready = false;
    setBusy(true);
    showStatus(optionsStatus, "Cargando vehículos y choferes de tu empresa…");
    try {
      const lists = await Promise.all([apiFetch("/empresa/vehiculos"), apiFetch("/empresa/choferes")]);
      if (!lists.every((list) => Array.isArray(list) && list.every((entry) => entry && Number.isSafeInteger(entry.id) && entry.id > 0))) {
        throw new Error("El servidor devolvió opciones de asignación no válidas.");
      }
      [vehicles, drivers] = lists;
      populate("vehicleId", vehicles, (vehicle) => `${vehicle.plate} — ${vehicle.brand} ${vehicle.model}`);
      populate("driverId", drivers, (driver) => driver.name);
      ready = vehicles.length > 0 && drivers.length > 0;
      showStatus(optionsStatus, ready ? "" : "Tu empresa necesita al menos un vehículo y un chofer para asignar un viaje.", ready ? "" : "error");
    } catch (error) {
      showStatus(optionsStatus, `${error.message} Usá Actualizar vehículos y choferes para reintentar.`, "error");
    } finally {
      setBusy(false);
      updatePreview();
    }
  }

  function payloadFromForm() {
    form.querySelectorAll("input, select").forEach((field) => field.setCustomValidity(""));
    const payload = {};
    ["origin", "destination", "clientIndustry", "guideAt"].forEach((name) => {
      payload[name] = input(name).value.trim();
      if (!payload[name]) input(name).setCustomValidity("Completá este campo.");
    });
    payload.cargoVolume = Number(input("cargoVolume").value);
    payload.vehicleId = Number(input("vehicleId").value);
    payload.driverId = Number(input("driverId").value);
    const vehicle = vehicles.find((entry) => entry.id === payload.vehicleId);
    if (!vehicle) input("vehicleId").setCustomValidity("Seleccioná un vehículo de tu empresa.");
    if (!drivers.some((entry) => entry.id === payload.driverId)) input("driverId").setCustomValidity("Seleccioná un chofer de tu empresa.");
    const day = payload.guideAt.slice(0, 10);
    if (day < today()) input("guideAt").setCustomValidity("La fecha no puede ser anterior a hoy en Montevideo.");
    if (!Number.isFinite(payload.cargoVolume) || payload.cargoVolume <= 0) {
      input("cargoVolume").setCustomValidity("El volumen debe ser mayor que cero.");
    } else if (vehicle && payload.cargoVolume > Number(vehicle.capacity)) {
      input("cargoVolume").setCustomValidity("El volumen supera la capacidad del vehículo seleccionado.");
    }
    if (vehicle && (vehicle.itvExpiresOn < day || vehicle.permitExpiresOn < day || vehicle.permitStartOn > day)) {
      input("vehicleId").setCustomValidity("El vehículo debe tener permiso e ITV vigentes a la fecha de la guía.");
    }
    return payload;
  }

  form.addEventListener("input", () => {
    // Changing the date or vehicle can also clear a dependent validation error.
    form.querySelectorAll("input, select").forEach((field) => field.setCustomValidity(""));
    updatePreview();
  });
  form.addEventListener("change", updatePreview);
  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (busy || created || !ready) return;
    const payload = payloadFromForm();
    input("guideAt").min = `${today()}T00:00`;
    if (!form.reportValidity()) return;
    setBusy(true);
    showStatus(status, "Creando guía y asignando viaje…");
    try {
      const trip = await apiFetch("/empresa/viajes", { method: "POST", body: JSON.stringify(payload) });
      created = true;
      showStatus(status, trip && Number.isSafeInteger(trip.id)
        ? `Viaje #${trip.id} creado y asignado. Podés consultarlo en Viajes; el chofer lo verá al actualizar su app.`
        : "El servidor aceptó la guía. Consultá Viajes para verificar la asignación antes de crear otra.", "success");
    } catch (error) {
      showStatus(status, `${error.message}${error.status === 0 ? " Si se perdió la conexión al guardar, revisá Viajes antes de reintentar para evitar duplicados." : ""}`, "error");
    } finally {
      setBusy(false);
    }
  });

  input("guideAt").min = `${today()}T00:00`;
  retry.addEventListener("click", loadOptions);
  updatePreview();
  loadOptions();
})();
