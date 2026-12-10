(function () {
  "use strict";

  const {
    appUrl,
    detectScope,
    getSession,
    requireSession,
    clearSession,
    defaultPageForUser,
    menuItemsForUser,
    userMatchesRequirement,
    refreshCurrentUser,
    getRoles
  } = window.CargaApi;

  const scope = detectScope();
  const session = requireSession(scope);
  if (!session) {
    return;
  }

  const header = document.querySelector("#appHeader");
  const requiredRolesAttr = document.body.dataset.roles || "RESPONSIBLE";
  const roleNames = {
    ADMINISTRATOR: "Administrador",
    AUTHORITY: "Autoridad",
    OFFICIAL: "Funcionario",
    RESPONSIBLE: "Responsable",
    DRIVER: "Chofer"
  };

  function formatRoleLabel(user) {
    const roles = getRoles(user);
    if (roles.length === 0) {
      return "Sin rol asignado";
    }
    return roles.map((r) => roleNames[r] || "Rol desconocido").join(" · ");
  }

  function renderHeader(currentUser) {
    const homeHref = appUrl(defaultPageForUser(currentUser, scope));
    const items = menuItemsForUser(currentUser, scope);
    const navLinks = items
      .map((item) => `<a data-page="${item.page}" href="${item.href}">${item.label}</a>`)
      .join("");
    const scopeLabel = scope === "backoffice" ? '<span class="scope-pill">Portal interno</span>' : "";

    header.innerHTML = `
      <a class="brand-line brand-link" href="${homeHref}">
        <span class="brand-mark" aria-hidden="true">cu</span><span>carga.uy</span>${scopeLabel}
      </a>
      <nav class="app-nav" aria-label="Menú principal">${navLinks}</nav>
      <div class="account-menu">
        <div>
          <span id="accountEmail"></span>
          <span class="cell-detail" id="accountRoleBadge"></span>
        </div>
        <button class="secondary-button compact-button" id="logoutButton" type="button">Salir</button>
      </div>`;

    document.querySelector("#accountEmail").textContent = currentUser.email || "Usuario autenticado";
    const roleBadge = document.querySelector("#accountRoleBadge");
    if (roleBadge) {
      roleBadge.textContent = formatRoleLabel(currentUser);
    }

    const currentLink = header.querySelector(`[data-page="${document.body.dataset.page}"]`);
    if (currentLink) {
      currentLink.setAttribute("aria-current", "page");
    }

    document.querySelector("#logoutButton").addEventListener("click", () => {
      clearSession(scope);
      const loginPath = scope === "backoffice" ? "backoffice/index.html?reason=logout" : "index.html?reason=logout";
      window.location.replace(appUrl(loginPath));
    });
  }

  function enforcePageRoleGuard(currentUser) {
    if (userMatchesRequirement(currentUser, requiredRolesAttr)) {
      return true;
    }
    const main = document.querySelector("#mainContent") || document.querySelector("main");
    if (main) {
      const targetHref = appUrl(defaultPageForUser(currentUser, scope));
      main.innerHTML = `
        <section class="content-panel pending-panel" role="alert" aria-labelledby="forbiddenTitle">
          <p class="eyebrow">Acceso restringido · 403</p>
          <h1 id="forbiddenTitle">No tenés permiso para acceder a esta sección.</h1>
          <p>Tu sesión está activa como <strong>${currentUser.email || "usuario"}</strong> (${formatRoleLabel(currentUser)}), pero esta pantalla requiere otro rol habilitado.</p>
          <div class="form-actions" style="justify-content: flex-start;">
            <a class="primary-button button-link" href="${targetHref}">Ir a mi panel principal</a>
          </div>
        </section>`;
    }
    return false;
  }

  renderHeader(session.user);

  if (session.mode === "demo") {
    const banner = document.createElement("p");
    banner.className = "demo-banner";
    banner.setAttribute("role", "note");
    banner.textContent = "Modo de prueba · Datos de ejemplo guardados en esta pestaña. Los cambios no se envían al servidor.";
    header.after(banner);
  }

  if (!enforcePageRoleGuard(session.user)) {
    refreshCurrentUser(scope);
  }

  if (typeof window.addEventListener === "function") {
    window.addEventListener("cargauy:session-updated", (event) => {
      const updatedUser = event.detail && event.detail.user ? event.detail.user : (getSession(scope) || {}).user;
      if (updatedUser) {
        renderHeader(updatedUser);
        enforcePageRoleGuard(updatedUser);
      }
    });

    window.addEventListener("pageshow", () => {
      const active = requireSession(scope);
      if (active) {
        renderHeader(active.user);
        enforcePageRoleGuard(active.user);
        document.body.hidden = false;
      }
    });

    window.addEventListener("pagehide", () => {
      document.body.hidden = true;
    });
  }

  document.body.hidden = false;
})();
