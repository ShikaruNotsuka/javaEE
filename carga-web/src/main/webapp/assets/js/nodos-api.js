(function () {
  "use strict";
  // Provisional N2 contract isolated here until its API is merged (see docs/api/nodos-backoffice.md).
  const base = "/admin/nodos";
  const call = (path, options = {}) => window.CargaApi.apiFetch(path, {
    ...options, requiredRole: "ADMINISTRATOR", scope: "backoffice"
  });
  window.CargaNodeApi = Object.freeze({
    list: () => call(base),
    save: (id, data) => call(id == null ? base : `${base}/${id}`, { method: id == null ? "POST" : "PUT", body: JSON.stringify(data) }),
    setActive: (id, active) => call(`${base}/${id}/estado`, { method: "PUT", body: JSON.stringify({ active }) }),
    rotate: id => call(`${base}/${id}/credencial`, { method: "POST" })
  });
})();
