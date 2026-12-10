(function () {
  "use strict";

  const { apiFetch, appUrl, defaultPageForUser, getSession, saveSession, clearSession } = window.CargaApi;
  const loginForm = document.querySelector("#loginPanel");
  const signupForm = document.querySelector("#signupPanel");
  const status = document.querySelector("#statusMessage");
  const demoButton = document.querySelector("#demoButton");
  const demoRoleSelect = document.querySelector("#demoRoleSelect");
  const tabButtons = Array.from(document.querySelectorAll("[data-tab]"));
  let authRevision = 0;

  function setStatus(message, type = "") {
    status.textContent = message;
    status.className = `status-message ${type}`;
  }

  function selectTab(tab) {
    loginForm.hidden = tab !== "login";
    signupForm.hidden = tab !== "signup";
    tabButtons.forEach((button) => {
      const selected = button.dataset.tab === tab;
      button.classList.toggle("active", selected);
      button.setAttribute("aria-selected", String(selected));
      button.tabIndex = selected ? 0 : -1;
    });
  }

  function setLoading(loading) {
    document.querySelectorAll("button").forEach((button) => {
      button.disabled = loading;
    });
  }

  function enterPanel(data, mode = "api") {
    saveSession(data, mode, "frontoffice");
    window.location.replace(appUrl(defaultPageForUser(data.user, "frontoffice")));
  }

  function loginError(error) {
    return [404, 501].includes(error.status)
      ? "La API de acceso no está disponible en esta dirección. Abrí la aplicación en el servidor backend para ingresar con tu cuenta."
      : error.message;
  }

  async function restoreSession() {
    const session = getSession("frontoffice");
    if (!session) {
      return;
    }
    if (session.mode === "demo") {
      window.location.replace(appUrl(defaultPageForUser(session.user, "frontoffice")));
      return;
    }
    const revision = authRevision;
    setLoading(true);
    setStatus("Validando sesión…");
    try {
      const user = await apiFetch("/auth/me", { scope: "frontoffice" });
      if (revision === authRevision) {
        enterPanel({ token: session.token, user });
      }
    } catch (error) {
      if (revision === authRevision) {
        clearSession("frontoffice");
        setStatus(error.message, "error");
      }
    } finally {
      if (revision === authRevision) {
        setLoading(false);
      }
    }
  }

  tabButtons.forEach((button, index) => {
    button.addEventListener("click", () => selectTab(button.dataset.tab));
    button.addEventListener("keydown", (event) => {
      if (["ArrowLeft", "ArrowRight", "Home", "End"].includes(event.key)) {
        event.preventDefault();
        const next = event.key === "Home" ? 0 : event.key === "End" ? tabButtons.length - 1
          : (index + (event.key === "ArrowRight" ? 1 : -1) + tabButtons.length) % tabButtons.length;
        selectTab(tabButtons[next].dataset.tab);
        tabButtons[next].focus();
      }
    });
  });

  loginForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!loginForm.reportValidity()) {
      return;
    }
    clearSession("frontoffice");
    authRevision++;
    setLoading(true);
    setStatus("Validando credenciales…");
    const fields = new FormData(loginForm);
    try {
      const data = await apiFetch("/auth/login", {
        authenticated: false,
        scope: "frontoffice",
        method: "POST",
        body: JSON.stringify({ email: fields.get("email").trim(), password: fields.get("password") })
      });
      loginForm.reset();
      enterPanel(data);
    } catch (error) {
      setStatus(loginError(error), "error");
    } finally {
      setLoading(false);
    }
  });

  signupForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!signupForm.reportValidity()) {
      return;
    }
    clearSession("frontoffice");
    authRevision++;
    setLoading(true);
    setStatus("Creando cuenta…");
    const fields = new FormData(signupForm);
    try {
      await apiFetch("/auth/signup", {
        authenticated: false,
        scope: "frontoffice",
        method: "POST",
        body: JSON.stringify({
          nationalId: fields.get("nationalId").trim(),
          email: fields.get("email").trim(),
          password: fields.get("password")
        })
      });
      document.querySelector("#loginEmail").value = fields.get("email").trim();
      signupForm.reset();
      selectTab("login");
      setStatus("Cuenta creada. Ingresá con tu correo y contraseña para registrar tu empresa o acceder a tu panel.", "success");
      document.querySelector("#loginPassword").focus();
    } catch (error) {
      setStatus(loginError(error), "error");
    } finally {
      setLoading(false);
    }
  });

  demoButton.addEventListener("click", () => {
    authRevision++;
    try {
      const preset = demoRoleSelect && demoRoleSelect.value ? demoRoleSelect.value : "RESPONSIBLE";
      enterPanel(window.CargaDemo.start(preset), "demo");
    } catch (error) {
      setStatus(error.message, "error");
    }
  });

  document.querySelector("#gubuyButton").addEventListener("click", () => {
    authRevision++;
    clearSession("frontoffice");
    window.location.replace(appUrl("api/auth/gubuy/login?client=web"));
  });

  const messages = {
    required: "Iniciá sesión para continuar.",
    expired: "Tu sesión venció. Volvé a ingresar.",
    disabled: "Tu cuenta fue desactivada. Comunicate con un administrador.",
    logout: "Sesión cerrada.",
    gubuy: "No se pudo ingresar con Keycloak. Volvé a intentar."
  };
  const params = new URLSearchParams(window.location.search);
  const reason = params.get("reason");
  if (messages[reason]) {
    setStatus(messages[reason], reason === "logout" ? "success" : "error");
  }
  selectTab("login");

  // CU-01: Keycloak vuelve con un código de un solo uso. Se saca de la URL antes de canjearlo
  // por el token, así no queda en el historial ni se puede reusar.
  const gubuyCode = params.get("gubuyCode");
  if (gubuyCode) {
    window.history.replaceState(null, "", window.location.pathname);
    authRevision++;
    clearSession("frontoffice");
    setLoading(true);
    setStatus("Ingresando con Keycloak…");
    apiFetch("/auth/gubuy/exchange", {
      authenticated: false,
      scope: "frontoffice",
      method: "POST",
      body: JSON.stringify({ code: gubuyCode })
    })
      .then((data) => enterPanel(data))
      .catch((error) => {
        setStatus(loginError(error), "error");
        setLoading(false);
      });
    return;
  }

  if (["expired", "disabled", "logout"].includes(reason)) {
    clearSession("frontoffice");
  } else {
    restoreSession();
  }
})();
