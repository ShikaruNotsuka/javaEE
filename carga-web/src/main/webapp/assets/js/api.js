(function () {
  "use strict";

  // Resolve from the script URL so /carga-uy/ and extensionless URLs work alike.
  const appBase = new URL("../../", document.currentScript.src);
  const frontofficeSessionKey = `carga.uy:${appBase.pathname}:session`;
  const backofficeSessionKey = `carga.uy:${appBase.pathname}:backoffice-session`;

  class ApiError extends Error {
    constructor(message, status = 0, code = "") {
      super(message);
      this.name = "ApiError";
      this.status = status;
      this.code = code;
    }
  }

  function appUrl(path = "") {
    return new URL(path, appBase).href;
  }

  function parseDateTime(value) {
    if (value == null || String(value).trim() === "") return null;
    const raw = String(value).trim();
    let source = raw;
    if (/^-?\d+(?:\.\d+)?$/.test(raw)) {
      const timestamp = Number(raw);
      source = Math.abs(timestamp) < 1e12 ? timestamp * 1000 : timestamp;
    } else if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?$/.test(raw)) {
      source = `${raw}-03:00`;
    }
    const date = new Date(source);
    return Number.isFinite(date.getTime()) ? date : null;
  }

  function formatDateTime(value) {
    const date = parseDateTime(value);
    return date ? new Intl.DateTimeFormat("es-UY", {
      timeZone: "America/Montevideo", day: "2-digit", month: "2-digit", year: "numeric",
      hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23"
    }).format(date) : "Sin fecha";
  }

  function formatCalendarDate(value) {
    const match = typeof value === "string" && /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
    if (!match) return "Sin fecha";
    const [, year, month, day] = match;
    const date = new Date(`${year}-${month}-${day}T12:00:00Z`);
    if (!Number.isFinite(date.getTime()) || date.toISOString().slice(0, 10) !== value) return "Sin fecha";
    return `${day}/${month}/${year}`;
  }

  function detectScope(explicitScope) {
    if (explicitScope === "backoffice" || explicitScope === "frontoffice") {
      return explicitScope;
    }
    if (typeof document !== "undefined" && document.body && document.body.dataset) {
      if (document.body.dataset.scope === "backoffice") {
        return "backoffice";
      }
      if (document.body.dataset.scope === "frontoffice") {
        return "frontoffice";
      }
    }
    if (typeof window !== "undefined" && window.location && typeof window.location.pathname === "string") {
      if (window.location.pathname.includes("/backoffice/")) {
        return "backoffice";
      }
    }
    return "frontoffice";
  }

  function keyForScope(scope) {
    return detectScope(scope) === "backoffice" ? backofficeSessionKey : frontofficeSessionKey;
  }

  function getRoles(user) {
    if (!user) {
      return [];
    }
    if (Array.isArray(user.roles)) {
      return user.roles.map((r) => String(r).toUpperCase());
    }
    if (typeof user.role === "string" && user.role.trim()) {
      return [user.role.trim().toUpperCase()];
    }
    return [];
  }

  function hasRole(user, role) {
    return getRoles(user).includes(String(role).toUpperCase());
  }

  function isResponsible(user) {
    return hasRole(user, "RESPONSIBLE");
  }

  function isOfficial(user) {
    return hasRole(user, "OFFICIAL");
  }

  function isAdministrator(user) {
    return hasRole(user, "ADMINISTRATOR");
  }

  function isAuthority(user) {
    return hasRole(user, "AUTHORITY");
  }

  function isCitizenWithoutRoles(user) {
    return Boolean(user) && getRoles(user).length === 0;
  }

  function isValidUserForScope(user, scope) {
    if (!user || typeof user !== "object") {
      return false;
    }
    const resolvedScope = detectScope(scope);
    if (resolvedScope === "backoffice") {
      return isAdministrator(user) || isAuthority(user);
    }
    return isResponsible(user) || isOfficial(user) || isCitizenWithoutRoles(user);
  }

  function defaultPageForUser(user, scope) {
    const resolvedScope = detectScope(scope);
    if (resolvedScope === "backoffice") {
      if (isAdministrator(user)) {
        return "backoffice/administradores/index.html";
      }
      if (isAuthority(user)) {
        return "backoffice/autoridades/index.html";
      }
      return "backoffice/index.html";
    }
    if (isResponsible(user)) {
      return "vehiculos.html";
    }
    if (isOfficial(user)) {
      return "frontoffice/funcionarios/index.html";
    }
    if (isCitizenWithoutRoles(user)) {
      return "frontoffice/ciudadanos/mi-empresa.html";
    }
    return "index.html";
  }

  function menuItemsForUser(user, scope) {
    const resolvedScope = detectScope(scope);
    const items = [];
    if (resolvedScope === "backoffice") {
      if (isAdministrator(user)) {
        items.push(
          { page: "admin-usuarios", label: "Usuarios", href: appUrl("backoffice/administradores/index.html") },
          { page: "admin-auditoria", label: "Auditoría", href: appUrl("backoffice/administradores/auditoria.html") },
          { page: "admin-nodos", label: "Nodos", href: appUrl("backoffice/administradores/nodos.html") },
          { page: "admin-inspection-parameters", label: "Fiscalización", href: appUrl("backoffice/administradores/parametros-fiscalizacion.html") }
        );
      }
      if (isAuthority(user)) {
        items.push(
          { page: "autoridad", label: "Panel de autoridad", href: appUrl("backoffice/autoridades/index.html") }
        );
      }
      return items;
    }
    if (isResponsible(user)) {
      items.push(
        { page: "vehiculos", label: "Vehículos", href: appUrl("vehiculos.html") },
        { page: "viajes", label: "Viajes", href: appUrl("viajes.html") },
        { page: "mis-infracciones", label: "Infracciones", href: appUrl("frontoffice/ciudadanos/infracciones.html") },
        { page: "choferes", label: "Choferes", href: appUrl("choferes.html") }
      );
    }
    if (isOfficial(user)) {
      items.push(
        { page: "funcionario-solicitudes", label: "Solicitudes y empresas", href: appUrl("frontoffice/funcionarios/index.html") },
        { page: "funcionario-monitoreo", label: "Monitoreo de viajes", href: appUrl("frontoffice/funcionarios/monitoreo.html") },
        { page: "funcionario-fiscalizacion", label: "Fiscalización", href: appUrl("frontoffice/funcionarios/fiscalizacion.html") },
        { page: "funcionario-infracciones", label: "Infracciones", href: appUrl("frontoffice/funcionarios/infracciones.html") }
      );
    }
    if (isCitizenWithoutRoles(user)) {
      items.push(
        { page: "mi-empresa", label: "Agregar empresa", href: appUrl("frontoffice/ciudadanos/mi-empresa.html") }
      );
    }
    return items;
  }

  function clearSession(scope) {
    try {
      sessionStorage.removeItem(keyForScope(scope));
    } catch (_) {
      // Access remains blocked even if browser storage is unavailable.
    }
  }

  function getSession(scope) {
    const resolvedScope = detectScope(scope);
    try {
      const session = JSON.parse(sessionStorage.getItem(keyForScope(resolvedScope)));
      if (session && typeof session.token === "string" && session.token.trim()
          && isValidUserForScope(session.user, resolvedScope)
          && ["api", "demo"].includes(session.mode)) {
        return session;
      }
    } catch (_) {
      // Invalid or unavailable storage is treated as a missing session.
    }
    clearSession(resolvedScope);
    return null;
  }

  function saveSession(response, mode = "api", scope) {
    const resolvedScope = detectScope(scope);
    if (!response || typeof response.token !== "string" || !response.token.trim()) {
      throw new ApiError("El servidor todavía no entrega el token necesario para acceder al panel.");
    }
    if (!isValidUserForScope(response.user, resolvedScope)) {
      if (resolvedScope === "backoffice") {
        throw new ApiError("Tu cuenta no tiene permisos para ingresar al portal interno (se requiere el rol de administrador o autoridad).", 403, "FORBIDDEN");
      }
      if (hasRole(response.user, "ADMINISTRATOR") || hasRole(response.user, "AUTHORITY")) {
        throw new ApiError("Tu cuenta pertenece al portal interno. Ingresá desde el acceso para administradores y autoridades.", 403, "FORBIDDEN");
      }
      throw new ApiError("Tu cuenta todavía no tiene el rol de responsable de empresa. Si sos chofer, ingresá desde la app móvil.", 403, "FORBIDDEN");
    }
    if (!["api", "demo"].includes(mode)) {
      throw new ApiError("El modo de sesión no es válido.");
    }
    try {
      sessionStorage.setItem(keyForScope(resolvedScope), JSON.stringify({
        token: response.token,
        user: response.user,
        mode,
        scope: resolvedScope
      }));
    } catch (_) {
      throw new ApiError("Habilitá el almacenamiento de sesión del navegador para continuar.");
    }
  }

  function goToLogin(reason, scope) {
    const resolvedScope = detectScope(scope);
    const loginPage = resolvedScope === "backoffice" ? "backoffice/index.html" : "index.html";
    window.location.replace(appUrl(`${loginPage}?reason=${encodeURIComponent(reason)}`));
  }

  function requireSession(scope) {
    const resolvedScope = detectScope(scope);
    const session = getSession(resolvedScope);
    if (!session) {
      goToLogin("required", resolvedScope);
    }
    return session;
  }

  function requireResponsible() {
    const session = getSession("frontoffice");
    if (!session) {
      goToLogin("required", "frontoffice");
      return null;
    }
    return session;
  }

  function requireRole(role, scope) {
    const inferredScope = scope || (["ADMINISTRATOR", "AUTHORITY"].includes(String(role).toUpperCase()) ? "backoffice" : "frontoffice");
    const session = requireSession(inferredScope);
    if (!session) {
      return null;
    }
    if (role && !hasRole(session.user, role)) {
      goToLogin("required", inferredScope);
      return null;
    }
    return session;
  }

  function userMatchesRequirement(user, requiredRoles) {
    if (!requiredRoles || requiredRoles.length === 0) {
      return true;
    }
    const list = Array.isArray(requiredRoles)
      ? requiredRoles
      : String(requiredRoles).split(",").map((r) => r.trim()).filter(Boolean);
    return list.some((req) => {
      if (req === "NONE" || req === "CITIZEN") {
        return isCitizenWithoutRoles(user);
      }
      return hasRole(user, req);
    });
  }

  async function refreshCurrentUser(scope) {
    const resolvedScope = detectScope(scope);
    const session = getSession(resolvedScope);
    if (!session || session.mode === "demo") {
      return session ? session.user : null;
    }
    try {
      const updatedUser = await apiFetch("/auth/me", { scope: resolvedScope, skipForbiddenRefresh: true });
      saveSession({ token: session.token, user: updatedUser }, session.mode, resolvedScope);
      if (typeof window !== "undefined" && typeof window.dispatchEvent === "function" && typeof CustomEvent === "function") {
        window.dispatchEvent(new CustomEvent("cargauy:session-updated", { detail: { user: updatedUser, scope: resolvedScope } }));
      }
      return updatedUser;
    } catch (_) {
      return null;
    }
  }

  async function apiFetch(path, options = {}) {
    const {
      authenticated = true,
      scope,
      requiredRole,
      responseType = "json",
      skipForbiddenRefresh = false,
      ...requestOptions
    } = options;
    const resolvedScope = detectScope(
      scope || (requiredRole && ["ADMINISTRATOR", "AUTHORITY"].includes(String(requiredRole).toUpperCase()) ? "backoffice" : undefined)
    );
    const session = authenticated ? (requiredRole ? requireRole(requiredRole, resolvedScope) : requireSession(resolvedScope)) : null;
    if (authenticated && !session) {
      throw new ApiError("Iniciá sesión para continuar.", 401);
    }
    if (!["json", "blob"].includes(responseType)) {
      throw new ApiError("El tipo de respuesta solicitado no es válido.");
    }
    if (!path.startsWith("/") || path.startsWith("//")) {
      throw new ApiError("La ruta de la API no es válida.");
    }
    if (session && session.mode === "demo") {
      return window.CargaDemo.request(path, { ...requestOptions, responseType });
    }

    const headers = new Headers(requestOptions.headers);
    headers.set("Accept", responseType === "blob" ? "text/csv" : "application/json");
    if (requestOptions.body && !(requestOptions.body instanceof FormData)) {
      headers.set("Content-Type", "application/json");
    }
    if (session) {
      headers.set("Authorization", `Bearer ${session.token}`);
    }

    let response;
    try {
      response = await fetch(appUrl(`api${path}`), {
        ...requestOptions, credentials: "same-origin", cache: "no-store", headers
      });
    } catch (error) {
      if (error.name === "AbortError") {
        throw error;
      }
      throw new ApiError("No pudimos conectar con el servidor. Revisá tu conexión y volvé a intentar.");
    }

    if (response.status === 204) {
      return null;
    }

    if (response.ok && responseType === "blob") {
      return response.blob();
    }

    const data = await response.json().catch(() => null);

    if (response.status === 401 && authenticated) {
      clearSession(resolvedScope);
      if (data && data.error === "ACCOUNT_DISABLED") {
        goToLogin("disabled", resolvedScope);
        throw new ApiError(
          typeof data.message === "string" ? data.message : "Tu cuenta fue desactivada. Comunicate con un administrador.",
          401,
          "ACCOUNT_DISABLED"
        );
      }
      goToLogin("expired", resolvedScope);
      throw new ApiError("Tu sesión venció. Volvé a ingresar.", 401, data && data.error ? data.error : "INVALID_TOKEN");
    }

    if (response.status === 403 && authenticated && !skipForbiddenRefresh) {
      refreshCurrentUser(resolvedScope);
    }

    if (!response.ok) {
      const fallback = response.status === 404
        ? "Este servicio todavía no está disponible. Volvé a intentar más tarde."
        : response.status === 403
          ? "No tenés permiso para realizar esta operación."
          : "No se pudo completar la operación. Volvé a intentar.";
      throw new ApiError(
        data && typeof data.message === "string" ? data.message : fallback,
        response.status,
        data && typeof data.error === "string" ? data.error : ""
      );
    }
    if (data === null) {
      throw new ApiError("El servidor devolvió una respuesta no válida.", response.status);
    }
    return data;
  }

  window.CargaApi = Object.freeze({
    ApiError,
    apiFetch,
    appUrl,
    parseDateTime,
    formatDateTime,
    formatCalendarDate,
    detectScope,
    getRoles,
    hasRole,
    isResponsible,
    isOfficial,
    isAdministrator,
    isAuthority,
    isCitizenWithoutRoles,
    defaultPageForUser,
    menuItemsForUser,
    userMatchesRequirement,
    getSession,
    saveSession,
    clearSession,
    requireSession,
    requireResponsible,
    requireRole,
    refreshCurrentUser
  });
})();
