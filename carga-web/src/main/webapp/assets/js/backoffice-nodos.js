(function () {
  "use strict";
  const api = window.CargaApi;
  const ui = window.CargaUi;
  const service = window.CargaNodeApi;
  const session = api.getSession("backoffice");
  if (!session || !api.isAdministrator(session.user)) return;
  const find = id => document.getElementById(id);
  let nodes = [];
  let editingId = null;
  let rotatingId = null;
  let busy = false;
  let revision = 0;
  let tripsRevision = 0;
  let activeTripsMap = null;
  let activeTripsLayer = null;
  let healthBadges = [];

  // These are presentation thresholds, not a guarantee that a device is working.
  function nodeHealth(node, now = Date.now()) {
    if (!node.active) return ["No evaluada", "unknown"];
    const seen = window.CargaApi.parseDateTime(node.lastSeenAt)?.getTime() ?? NaN;
    const age = now - seen;
    if (!Number.isFinite(age) || age < 0) return ["Desconocida", "unknown"];
    if (age <= 5 * 60 * 1000) return ["Reciente", "good"];
    if (age <= 20 * 60 * 1000) return ["Demorada", "warning"];
    return ["Sin comunicación reciente", "critical"];
  }

  function popupText(value) {
    const element = document.createElement("div");
    element.className = "nodes-map-popup";
    element.textContent = value;
    return element;
  }

  function parsePolyline(raw) {
    if (!raw) return [];
    if (Array.isArray(raw)) return raw;
    try {
      const parsed = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed : [];
    } catch {
      return [];
    }
  }

  function renderActiveTripsOnNodes(trips) {
    const rowsEl = find("activeTripsNodesRows");
    const stateEl = find("activeTripsNodesState");
    const wrapEl = find("activeTripsNodesTableWrap");
    const countEl = find("activeTripsCountLabel");
    if (!rowsEl || !stateEl || !wrapEl) return;

    const list = Array.isArray(trips) ? trips : [];
    rowsEl.replaceChildren();
    if (countEl) countEl.textContent = `${list.length} ${list.length === 1 ? "viaje" : "viajes"} en curso`;

    if (!list.length) {
      wrapEl.hidden = true;
      stateEl.hidden = false;
      stateEl.textContent = "No hay viajes activos en este momento.";
    } else {
      stateEl.hidden = true;
      wrapEl.hidden = false;
      for (const item of list) {
        const tr = document.createElement("tr");
        const lastPos = item.lastPosition;
        const posLabel = lastPos
          ? `${lastPos.latitude}, ${lastPos.longitude} (${ui.date(lastPos.recordedAt)})`
          : "Sin pulso GPS recibido";
        cell(tr, `#${item.tripId}`);
        cell(tr, item.licensePlate || `Vehículo #${item.vehicleId}`);
        cell(tr, item.companyName || "—");
        cell(tr, item.nodeName ? `${item.nodeName} (#${item.nodeId})` : "Flota / Sin nodo fijo");
        cell(tr, `${item.origin || "—"} → ${item.destination || "—"}`);
        cell(tr, posLabel);
        rowsEl.append(tr);
      }
    }

    const mapEl = find("nodesActiveTripsMap");
    if (typeof window.L !== "undefined" && mapEl && typeof mapEl.getBoundingClientRect === "function") {
      try {
        if (!activeTripsMap) {
          activeTripsMap = window.L.map(mapEl).setView([-34.60, -56.40], 7);
          window.L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 18,
            attribution: "&copy; OpenStreetMap"
          }).addTo(activeTripsMap);
          activeTripsLayer = window.L.layerGroup().addTo(activeTripsMap);
        }
        activeTripsLayer.clearLayers();
        const bounds = [];

        for (const item of list) {
          const expected = parsePolyline(item.routePolyline);
          if (expected.length >= 2) {
            window.L.polyline(expected, {
              color: "#2563eb",
              weight: 3.5,
              dashArray: "6, 6",
              opacity: 0.8
            }).bindPopup(popupText(`Ruta esperada del viaje #${item.tripId} (${item.origin || "—"} → ${item.destination || "—"})`)).addTo(activeTripsLayer);
            expected.forEach(pt => bounds.push(pt));
          }

          const positions = Array.isArray(item.positions) ? item.positions : [];
          const coords = positions
            .filter(p => typeof p.latitude === "number" && typeof p.longitude === "number")
            .map(p => [p.latitude, p.longitude]);

          if (coords.length >= 2) {
            window.L.polyline(coords, {
              color: "#16a34a",
              weight: 3.5,
              opacity: 0.9
            }).bindPopup(popupText(`Recorrido GPS del viaje #${item.tripId} (${item.licensePlate || "Sin matrícula"})`)).addTo(activeTripsLayer);
          }

          positions.forEach((p, idx) => {
            if (typeof p.latitude !== "number" || typeof p.longitude !== "number") return;
            const isLast = idx === positions.length - 1;
            const pt = [p.latitude, p.longitude];
            bounds.push(pt);
            window.L.circleMarker(pt, {
              radius: isLast ? 7 : 4,
              color: isLast ? "#15803d" : "#2563eb",
              fillColor: isLast ? "#22c55e" : "#60a5fa",
              fillOpacity: 0.9,
              weight: 2
            }).bindPopup(popupText(
              `${item.licensePlate || "Sin matrícula"} · Viaje #${item.tripId}\n` +
              `${isLast ? "Última posición" : `Punto #${idx + 1}`}: ${p.latitude}, ${p.longitude}\n` +
              `Fecha: ${ui.date(p.recordedAt)}`
            )).addTo(activeTripsLayer);
          });
        }

        setTimeout(() => {
          activeTripsMap.invalidateSize();
          if (bounds.length > 0) {
            activeTripsMap.fitBounds(bounds, { padding: [24, 24], maxZoom: 12 });
          }
        }, 60);
      } catch {
        // Ignorar en entorno de test sin DOM completo
      }
    }
  }

  async function loadActiveTrips() {
    if (!find("activeTripsNodesRows")) return;
    const current = ++tripsRevision;
    find("activeTripsNodesState").hidden = false;
    find("activeTripsNodesState").textContent = "Cargando viajes activos…";
    find("activeTripsNodesTableWrap").hidden = true;
    find("activeTripsCountLabel").textContent = "";
    if (activeTripsLayer) activeTripsLayer.clearLayers();
    try {
      const trips = await api.apiFetch("/admin/nodos/active-trips", {
        scope: "backoffice",
        requiredRole: "ADMINISTRATOR"
      });
      if (current === tripsRevision) renderActiveTripsOnNodes(ui.list(trips));
    } catch {
      if (current !== tripsRevision) return;
      find("activeTripsNodesRows").replaceChildren();
      if (activeTripsLayer) activeTripsLayer.clearLayers();
      find("activeTripsNodesState").textContent = "No se pudieron cargar los viajes activos. Intentá actualizar.";
    }
  }

  function clearCredential() {
    find("nodeCredential").value = "";
    ui.status(find("credentialStatus"));
  }
  function hideCredential() {
    clearCredential();
    if (find("credentialDialog").open) find("credentialDialog").close();
  }
  function showCredential(data) {
    hideCredential();
    const rawCred = data?.credential || data?.plainCredential;
    if (typeof rawCred === "string" && rawCred) {
      if (document.visibilityState === "hidden") {
        ui.status(find("nodesStatus"), "La credencial ya no se puede mostrar. Regenerala cuando puedas copiarla y configurar el nodo.", "error");
        return;
      }
      find("nodeCredential").value = rawCred;
      find("credentialDialog").showModal();
    }
  }
  function setBusy(value) {
    busy = value;
    for (const button of document.querySelectorAll("button")) {
      if (!["copyCredential", "closeCredential"].includes(button.id)) button.disabled = value;
    }
  }
  function errorMessage(error) {
    return [404, 501].includes(error.status)
      ? "La gestión de nodos no está disponible en este servidor. Podés volver a intentar más tarde o ingresar al portal interno en modo de prueba."
      : error.message;
  }
  function cell(row, value) { const node = ui.text("td", value); row.append(node); return node; }
  function edit(node = null) {
    if (busy) return;
    hideCredential();
    editingId = node ? node.id : null;
    find("nodeForm").reset();
    find("nodeDialogTitle").textContent = node ? `Modificar nodo #${node.id}` : "Nuevo nodo";
    find("nodeName").value = node?.name || "";
    find("nodeType").value = node?.nodeType || "TRACKING";
    find("nodeBaseUrl").value = node?.baseUrl || "";
    find("nodeVehicleId").value = node?.vehicleId || "";
    find("nodeActive").checked = node ? node.active : true;
    ui.status(find("nodeFormStatus"));
    find("nodeDialog").showModal();
  }
  async function toggle(node) {
    if (busy) return;
    hideCredential(); setBusy(true);
    try {
      await service.setActive(node.id, !node.active);
      ui.status(find("nodesStatus"), `Nodo ${node.active ? "desactivado" : "activado"}.`, "success");
      await load(false);
    } catch (error) { ui.status(find("nodesStatus"), errorMessage(error), "error"); }
    finally { setBusy(false); }
  }
  function render() {
    const type = find("nodeTypeFilter").value;
    const active = find("nodeActiveFilter").value;
    const visible = nodes.filter(node => (!type || node.nodeType === type) && (!active || String(node.active) === active));
    find("nodeRows").replaceChildren();
    healthBadges = [];
    for (const node of visible) {
      const row = document.createElement("tr");
      cell(row, `${node.name} · #${node.id}`);
      cell(row, node.nodeType === "SCALE" ? "Balanza" : node.nodeType === "TRACKING" ? "Seguimiento" : "Tipo desconocido");
      cell(row, "").replaceChildren(ui.text("span", node.active ? "Activo" : "Desactivado", `status-badge ${node.active ? "finished" : "unknown"}`));
      const [healthLabel, healthClass] = nodeHealth(node);
      const healthBadge = ui.text("span", healthLabel, `status-badge node-health ${healthClass}`);
      healthBadges.push({ node, badge: healthBadge });
      cell(row, "").replaceChildren(healthBadge);
      cell(row, node.lastSeenAt ? ui.date(node.lastSeenAt) : "Sin comunicación registrada");
      cell(row, node.nodeType === "SCALE" ? node.baseUrl || "Sin URL" : node.vehicleId ? `Vehículo #${node.vehicleId}` : "Flota");
      const actions = document.createElement("div"); actions.className = "row-actions";
      actions.append(ui.button("Modificar", () => edit(node)), ui.button(node.active ? "Desactivar" : "Activar", () => toggle(node)),
        ui.button("Regenerar credencial", () => {
          if (busy) return;
          hideCredential(); rotatingId = node.id;
          find("rotateNodeDescription").textContent = `Nodo ${node.name} (#${node.id}).`;
          ui.status(find("rotateNodeStatus")); find("rotateNodeDialog").showModal();
        }));
      cell(row, "").replaceChildren(actions); find("nodeRows").append(row);
    }
    find("nodeListState").textContent = visible.length ? `${visible.length} nodos encontrados.` : "No hay nodos para los filtros seleccionados.";
    find("nodeTable").hidden = !visible.length;
  }
  async function load(clearStatus = true) {
    const current = ++revision;
    find("nodeTable").hidden = true; find("nodeListState").textContent = "Cargando nodos…";
    if (clearStatus) ui.status(find("nodesStatus"));
    try {
      const result = ui.list(await service.list());
      if (current !== revision) return;
      // Only keep displayable fields; even an unexpected secret in a list is discarded.
      nodes = result.map(({ id, name, nodeType, active, baseUrl, vehicleId, lastSeenAt }) => ({ id, name, nodeType, active, baseUrl, vehicleId, lastSeenAt }));
      render();
    } catch (error) {
      if (current === revision) {
        nodes = []; find("nodeRows").replaceChildren(); find("nodeListState").textContent = "No se pudo cargar el listado.";
        ui.status(find("nodesStatus"), errorMessage(error), "error");
      }
    }
  }
  find("nodeForm").addEventListener("submit", async event => {
    event.preventDefault();
    if (busy || !find("nodeForm").reportValidity()) return;
    const data = { name: find("nodeName").value.trim(), nodeType: find("nodeType").value, active: find("nodeActive").checked,
      baseUrl: find("nodeBaseUrl").value.trim() || null, vehicleId: find("nodeVehicleId").value ? Number(find("nodeVehicleId").value) : null };
    if (!data.name) { ui.status(find("nodeFormStatus"), "El nombre es obligatorio.", "error"); return; }
    if (data.nodeType === "SCALE" && !data.baseUrl) { ui.status(find("nodeFormStatus"), "La balanza necesita una URL.", "error"); return; }
    if (data.baseUrl && !/^https?:\/\//i.test(data.baseUrl)) { ui.status(find("nodeFormStatus"), "La URL debe comenzar con HTTPS o HTTP para Docker local.", "error"); return; }
    if (data.vehicleId !== null && (!Number.isSafeInteger(data.vehicleId) || data.vehicleId <= 0)) {
      ui.status(find("nodeFormStatus"), "El vehículo debe tener un identificador positivo.", "error"); return;
    }
    setBusy(true); ui.status(find("nodeFormStatus"), "Guardando nodo…");
    try {
      const created = editingId == null;
      const result = await service.save(editingId, data);
      const hasCred = Boolean(result?.credential || result?.plainCredential);
      find("nodeDialog").close();
      ui.status(find("nodesStatus"), created && !hasCred
        ? "Nodo creado. No se recibió una credencial; podés regenerarla desde el listado." : "Nodo guardado.", "success");
      showCredential(result);
      await load(false);
    } catch (error) { ui.status(find("nodeFormStatus"), errorMessage(error), "error"); }
    finally { setBusy(false); }
  });
  find("confirmRotateNode").addEventListener("click", async () => {
    if (busy || rotatingId == null) return;
    setBusy(true); ui.status(find("rotateNodeStatus"), "Regenerando credencial…");
    try {
      const result = await service.rotate(rotatingId);
      const hasCred = Boolean(result?.credential || result?.plainCredential);
      find("rotateNodeDialog").close();
      showCredential(result);
      ui.status(find("nodesStatus"), hasCred ? "Credencial regenerada. Actualizá la configuración del nodo."
        : "La operación finalizó sin devolver una credencial. Consultá con el administrador del servicio antes de reintentar.", hasCred ? "success" : "error");
      await load(false);
      rotatingId = null;
    } catch (error) { ui.status(find("rotateNodeStatus"), errorMessage(error), "error"); }
    finally { setBusy(false); }
  });
  find("copyCredential").addEventListener("click", async () => {
    if (!find("nodeCredential").value) return;
    try {
      await navigator.clipboard.writeText(find("nodeCredential").value);
      ui.status(find("credentialStatus"), "Credencial copiada.", "success");
    } catch {
      find("nodeCredential").focus(); find("nodeCredential").select();
      ui.status(find("credentialStatus"), "No se pudo copiar automáticamente. Copiá el texto seleccionado.", "error");
    }
  });
  find("newNode").addEventListener("click", () => edit());
  find("refreshNodes").addEventListener("click", () => { hideCredential(); load(); loadActiveTrips(); });
  find("nodeFilters").addEventListener("submit", event => { event.preventDefault(); render(); });
  find("cancelNode").addEventListener("click", () => find("nodeDialog").close());
  find("cancelRotateNode").addEventListener("click", () => { rotatingId = null; find("rotateNodeDialog").close(); });
  find("closeCredential").addEventListener("click", hideCredential);
  find("credentialDialog").addEventListener("close", clearCredential);
  find("credentialDialog").addEventListener("cancel", clearCredential);
  // Avoid persisting the one-time secret in browser history snapshots or a hidden tab.
  window.addEventListener("pagehide", hideCredential);
  document.addEventListener("visibilitychange", () => { if (document.visibilityState === "hidden") hideCredential(); });
  if (typeof window.L === "undefined") {
    find("nodesActiveTripsMap").hidden = true;
    find("nodesMapUnavailable").hidden = false;
  }
  load();
  loadActiveTrips();
  if (typeof window.setInterval === "function") window.setInterval(() => {
    for (const { node, badge } of healthBadges) {
      const [label, color] = nodeHealth(node);
      badge.textContent = label;
      badge.className = `status-badge node-health ${color}`;
    }
  }, 60 * 1000);
})();
