(function () {
  "use strict";

  const { apiFetch, getSession, isAdministrator } = window.CargaApi;
  const session = getSession("backoffice");
  if (!session || !isAdministrator(session.user)) {
    return;
  }

  const rows = document.querySelector("#userRows");
  const table = document.querySelector("#userTable");
  const listState = document.querySelector("#listState");
  const pageStatus = document.querySelector("#pageStatus");
  const refreshButton = document.querySelector("#refreshUsersButton");
  const filterForm = document.querySelector("#filterUsersForm");
  const openCreateButton = document.querySelector("#openCreateUserButton");
  const createDialog = document.querySelector("#createUserDialog");
  const createForm = document.querySelector("#createUserForm");
  const createStatus = document.querySelector("#createUserStatus");

  let users = [];
  const roleNames = { ADMINISTRATOR: "Administrador", AUTHORITY: "Autoridad", OFFICIAL: "Funcionario", RESPONSIBLE: "Responsable", DRIVER: "Chofer", CITIZEN: "Ciudadano" };
  const roleLabel = role => roleNames[role] || "Rol desconocido";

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

  function render() {
    rows.replaceChildren();
    users.forEach((u) => {
      const tr = document.createElement("tr");
      cell(tr, `#${u.id}`);
      cell(tr, u.nationalId).className = "plate-cell";
      cell(tr, u.email);
      cell(tr, Array.isArray(u.roles) && u.roles.length ? u.roles.map(roleLabel).join(", ") : "Sin roles");
      cell(tr, u.companyId ? `Empresa #${u.companyId}` : "—");

      const badge = document.createElement("span");
      badge.className = `status-badge ${u.active ? "finished" : "unknown"}`;
      badge.textContent = u.active ? "Activo" : "Desactivado";
      cell(tr, "").replaceChildren(badge);

      const actionsTd = cell(tr, "");
      actionsTd.replaceChildren();
      const group = document.createElement("div");
      group.className = "row-actions";

      const toggleBtn = document.createElement("button");
      toggleBtn.type = "button";
      toggleBtn.className = u.active ? "text-button danger-text" : "text-button";
      toggleBtn.dataset.action = "toggle-active";
      toggleBtn.dataset.id = String(u.id);
      toggleBtn.textContent = u.active ? "Desactivar" : "Activar";
      group.append(toggleBtn);

      ["OFFICIAL", "AUTHORITY", "ADMINISTRATOR"].forEach((role) => {
        const has = Array.isArray(u.roles) && u.roles.includes(role);
        const roleBtn = document.createElement("button");
        roleBtn.type = "button";
        roleBtn.className = "text-button";
        roleBtn.dataset.action = has ? "remove-role" : "add-role";
        roleBtn.dataset.id = String(u.id);
        roleBtn.dataset.role = role;
        roleBtn.textContent = `${has ? "−" : "+"} ${roleLabel(role)}`;
        group.append(roleBtn);
      });

      actionsTd.append(group);
      rows.append(tr);
    });

    document.querySelector("#userCount").textContent = `(${users.length})`;
    table.hidden = users.length === 0;
    listState.hidden = users.length > 0;
    listState.textContent = "No se encontraron usuarios con los filtros seleccionados.";
  }

  async function loadUsers(message = "") {
    refreshButton.disabled = true;
    setStatus(pageStatus, message, message ? "success" : "");
    const params = new URLSearchParams();
    const role = document.querySelector("#filterRole").value;
    const active = document.querySelector("#filterActive").value;
    const q = document.querySelector("#filterQuery").value.trim();
    if (role) params.set("role", role);
    if (active) params.set("active", active);
    if (q) params.set("q", q);
    const qs = params.toString();

    try {
      users = await apiFetch(`/admin/usuarios${qs ? `?${qs}` : ""}`, { scope: "backoffice" });
      render();
    } catch (error) {
      setStatus(pageStatus, error.message, "error");
    } finally {
      refreshButton.disabled = false;
    }
  }

  rows.addEventListener("click", async (event) => {
    const button = event.target.closest("button[data-action]");
    if (!button) return;
    const target = users.find((u) => String(u.id) === button.dataset.id);
    if (!target) return;

    button.disabled = true;
    try {
      if (button.dataset.action === "toggle-active") {
        await apiFetch(`/admin/usuarios/${target.id}/estado`, {
          scope: "backoffice",
          method: "PUT",
          body: JSON.stringify({ active: !target.active })
        });
        await loadUsers(`Estado de ${target.email} actualizado.`);
      } else if (button.dataset.action === "add-role" || button.dataset.action === "remove-role") {
        const role = button.dataset.role;
        const adding = button.dataset.action === "add-role";
        await apiFetch(`/admin/usuarios/${target.id}/roles/${role}`, {
          scope: "backoffice",
          method: adding ? "PUT" : "DELETE"
        });
        await loadUsers(`Rol ${roleLabel(role)} ${adding ? "asignado a" : "quitado de"} ${target.email}.`);
      }
    } catch (error) {
      setStatus(pageStatus, error.message, "error");
      button.disabled = false;
    }
  });

  createForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!createForm.reportValidity()) return;
    const fd = new FormData(createForm);
    setStatus(createStatus, "Creando usuario interno…");
    try {
      const created = await apiFetch("/admin/usuarios", {
        scope: "backoffice",
        method: "POST",
        body: JSON.stringify({
          nationalId: fd.get("nationalId").trim(),
          email: fd.get("email").trim(),
          password: fd.get("password"),
          roles: [fd.get("role")]
        })
      });
      createDialog.close();
      createForm.reset();
      await loadUsers(`Usuario interno ${created.email} creado.`);
    } catch (error) {
      setStatus(createStatus, error.message, "error");
    }
  });

  filterForm.addEventListener("change", () => loadUsers());
  filterForm.addEventListener("input", () => loadUsers());
  openCreateButton.addEventListener("click", () => {
    createForm.reset();
    setStatus(createStatus, "");
    createDialog.showModal();
  });
  document.querySelector("#closeCreateUserButton").addEventListener("click", () => createDialog.close());
  document.querySelector("#cancelCreateUserButton").addEventListener("click", () => createDialog.close());
  refreshButton.addEventListener("click", () => loadUsers());

  loadUsers();
})();
