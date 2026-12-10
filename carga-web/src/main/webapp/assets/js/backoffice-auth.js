(function () {
  "use strict";

  const { apiFetch, appUrl, defaultPageForUser, getSession, saveSession, clearSession } = window.CargaApi;
  const loginForm = document.querySelector("#backofficeLoginForm");
  const status = document.querySelector("#statusMessage");
  const demoButton = document.querySelector("#backofficeDemoButton");
  const demoRoleSelect = document.querySelector("#backofficeDemoRole");
  let authRevision = 0;

  function setStatus(message, type = "") {
    status.textContent = message;
    status.className = `status-message ${type}`;
  }

  function setLoading(loading) {
    document.querySelectorAll("button").forEach((button) => {
      button.disabled = loading;
    });
  }

  function enterBackoffice(data, mode = "api") {
    saveSession(data, mode, "backoffice");
    window.location.replace(appUrl(defaultPageForUser(data.user, "backoffice")));
  }

  function loginError(error) {
    return [404, 501].includes(error.status)
      ? "La API de acceso no está disponible en esta dirección. Abrí la aplicación en el servidor backend para ingresar."
      : error.message;
  }

  async function restoreSession() {
    const session = getSession("backoffice");
    if (!session) {
      return;
    }
    if (session.mode === "demo") {
      window.location.replace(appUrl(defaultPageForUser(session.user, "backoffice")));
      return;
    }
    const revision = authRevision;
    setLoading(true);
    setStatus("Validando sesión del portal interno…");
    try {
      const user = await apiFetch("/auth/me", { scope: "backoffice" });
      if (revision === authRevision) {
        enterBackoffice({ token: session.token, user });
      }
    } catch (error) {
      if (revision === authRevision) {
        clearSession("backoffice");
        setStatus(error.message, "error");
      }
    } finally {
      if (revision === authRevision) {
        setLoading(false);
      }
    }
  }

  loginForm.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!loginForm.reportValidity()) {
      return;
    }
    clearSession("backoffice");
    authRevision++;
    setLoading(true);
    setStatus("Validando credenciales internas…");
    const fields = new FormData(loginForm);
    try {
      const data = await apiFetch("/auth/login", {
        authenticated: false,
        scope: "backoffice",
        method: "POST",
        body: JSON.stringify({
          email: fields.get("email").trim(),
          password: fields.get("password")
        })
      });
      loginForm.reset();
      enterBackoffice(data);
    } catch (error) {
      setStatus(loginError(error), "error");
    } finally {
      setLoading(false);
    }
  });

  demoButton.addEventListener("click", () => {
    authRevision++;
    try {
      const role = demoRoleSelect && demoRoleSelect.value ? demoRoleSelect.value : "ADMINISTRATOR";
      enterBackoffice(window.CargaDemo.start(role), "demo");
    } catch (error) {
      setStatus(error.message, "error");
    }
  });

  const messages = {
    required: "Iniciá sesión con una cuenta de administrador o autoridad para acceder al backoffice.",
    expired: "Tu sesión de backoffice venció. Volvé a ingresar.",
    disabled: "Tu cuenta fue desactivada. Comunicate con otro administrador.",
    logout: "Sesión de backoffice cerrada."
  };
  const reason = new URLSearchParams(window.location.search).get("reason");
  if (messages[reason]) {
    setStatus(messages[reason], reason === "logout" ? "success" : "error");
  }
  if (["expired", "disabled", "logout"].includes(reason)) {
    clearSession("backoffice");
  } else {
    restoreSession();
  }
})();
