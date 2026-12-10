(function () {
  "use strict";

  const { apiFetch, appUrl, getSession, isResponsible, refreshCurrentUser } = window.CargaApi;
  const session = getSession("frontoffice");
  if (!session) {
    return;
  }

  const form = document.querySelector("#companyApplicationForm");
  const submitBtn = document.querySelector("#submitApplicationButton");
  const refreshBtn = document.querySelector("#refreshMyApplicationButton");
  const pageStatus = document.querySelector("#pageStatus");
  const container = document.querySelector("#myApplicationsContainer");

  function setStatus(message, type = "") {
    pageStatus.textContent = message;
    pageStatus.className = `status-message ${type}`;
  }

  function renderApplications(list) {
    container.replaceChildren();
    if (!list.length) {
      const p = document.createElement("p");
      p.className = "field-hint";
      p.textContent = "Todavía no enviaste ninguna solicitud de empresa. Completá el formulario para iniciar el trámite.";
      container.append(p);
      submitBtn.disabled = false;
      return;
    }

    const hasPendingOrApproved = list.some((a) => ["PENDING", "APPROVED", "ACCEPTED"].includes(String(a.status).toUpperCase()));
    submitBtn.disabled = hasPendingOrApproved;

    list.forEach((app) => {
      const card = document.createElement("div");
      card.style.padding = "12px 0";
      card.style.borderBottom = "1px solid var(--line)";

      const st = String(app.status || "PENDING").toUpperCase();
      const badge = document.createElement("span");
      badge.className = `status-badge ${["APPROVED", "ACCEPTED"].includes(st) ? "finished" : st === "PENDING" ? "in-progress" : "unknown"}`;
      badge.textContent = ["APPROVED", "ACCEPTED"].includes(st) ? "Aprobada" : st === "PENDING" ? "Pendiente de revisión" : st === "REJECTED" ? "Rechazada" : "Estado desconocido";

      const title = document.createElement("p");
      title.style.margin = "8px 0 4px";
      const legalName = document.createElement("strong");
      legalName.textContent = app.legalName || "";
      title.append(legalName, ` · RUT ${app.rut || ""}`);

      const detail = document.createElement("p");
      detail.className = "field-hint";
      detail.style.margin = "4px 0";
      detail.textContent = `${app.commercialName || ""} — ${app.address || ""}`;

      card.append(badge, title, detail);

      if (app.rejectionReason) {
        const reason = document.createElement("p");
        reason.className = "status-message error";
        reason.style.marginTop = "6px";
        reason.textContent = `Motivo de rechazo: ${app.rejectionReason}`;
        card.append(reason);
      }

      container.append(card);
    });
  }

  async function loadMyApplications(message = "") {
    refreshBtn.disabled = true;
    if (message) setStatus(message, "success");
    try {
      const updatedUser = await refreshCurrentUser("frontoffice");
      if (updatedUser && isResponsible(updatedUser)) {
        window.location.replace(appUrl("vehiculos.html"));
        return;
      }
      const list = await apiFetch("/company-applications/mine");
      renderApplications(Array.isArray(list) ? list : []);
    } catch (error) {
      setStatus(error.message, "error");
    } finally {
      refreshBtn.disabled = false;
    }
  }

  form.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!form.reportValidity()) return;
    const fd = new FormData(form);
    submitBtn.disabled = true;
    setStatus("Enviando solicitud de empresa…");
    try {
      await apiFetch("/company-applications", {
        method: "POST",
        body: JSON.stringify({
          rut: fd.get("rut").trim(),
          legalName: fd.get("legalName").trim(),
          commercialName: fd.get("commercialName").trim() || null,
          address: fd.get("address").trim()
        })
      });
      form.reset();
      await loadMyApplications("Solicitud enviada. Un funcionario la revisará a la brevedad.");
    } catch (error) {
      setStatus(error.message, "error");
      submitBtn.disabled = false;
    }
  });

  refreshBtn.addEventListener("click", () => loadMyApplications("Estado actualizado."));
  loadMyApplications();
})();
