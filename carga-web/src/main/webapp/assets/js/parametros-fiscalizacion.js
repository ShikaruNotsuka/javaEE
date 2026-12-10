(function () {
  "use strict";

  const { apiFetch, getSession, isAdministrator, formatDateTime, parseDateTime } = window.CargaApi;
  const session = getSession("backoffice");
  if (!session || !isAdministrator(session.user)) return;

  const cards = document.querySelector("#inspectionParameterCards");
  const state = document.querySelector("#inspectionParametersState");
  const status = document.querySelector("#inspectionParametersStatus");
  const historyRows = document.querySelector("#parameterHistoryRows");
  const historyTable = document.querySelector("#parameterHistoryTable");
  const historyState = document.querySelector("#parameterHistoryState");
  const specifications = {
    OVERWEIGHT_TOLERANCE_KG: { label: "Exceso de carga", max: 45000, unit: "kg" },
    DEFENSE_PERIOD_DAYS: { label: "Plazo de descargo", min: 1, max: 365, unit: "días" },
    ROUTE_DEVIATION_TOLERANCE_KM: { label: "Desvío de ruta", max: 571, unit: "km" }
  };
  let parameters = [];

  function setStatus(message, type = "") {
    status.textContent = message;
    status.className = `status-message ${type}`;
  }

  function cell(row, text) {
    const td = document.createElement("td");
    td.textContent = text == null || text === "" ? "—" : String(text);
    row.append(td);
  }

  function renderHistory() {
    const history = parameters.flatMap(parameter => (parameter.history || []).map(item => ({
      ...item,
      parameterName: specifications[parameter.key]?.label || parameter.name || "Parámetro desconocido"
    }))).sort((a, b) => (parseDateTime(b.validFrom)?.getTime() || 0) - (parseDateTime(a.validFrom)?.getTime() || 0));
    historyRows.replaceChildren();
    historyTable.hidden = history.length === 0;
    historyState.hidden = history.length > 0;
    historyState.textContent = history.length ? "" : "Todavía no hay cambios registrados.";
    history.forEach(item => {
      const row = document.createElement("tr");
      cell(row, item.changedByEmail);
      cell(row, formatDateTime(item.validFrom));
      cell(row, item.parameterName);
      cell(row, item.previousValue == null ? "—" : `${item.previousValue} ${item.unit || ""}`.trim());
      cell(row, `${item.value} ${item.unit || ""}`.trim());
      historyRows.append(row);
    });
  }

  function render() {
    cards.replaceChildren();
    parameters.forEach(parameter => {
      const spec = specifications[parameter.key];
      if (!spec) return;
      const article = document.createElement("article");
      article.className = "card";

      const heading = document.createElement("h3");
      heading.textContent = spec.label;
      article.append(heading);
      const description = document.createElement("p");
      description.className = "muted";
      description.textContent = parameter.description || "";
      article.append(description);

      const form = document.createElement("form");
      form.dataset.key = parameter.key;
      const current = document.createElement("p");
      current.className = "field-hint";
      current.textContent = `Valor actual: ${parameter.value} ${spec.unit}`;
      form.append(current);

      const label = document.createElement("label");
      const inputId = `parameter-${parameter.key}`;
      label.htmlFor = inputId;
      label.textContent = `Nuevo valor (0–${spec.max} ${spec.unit})`;
      form.append(label);

      const slider = document.createElement("input");
      slider.type = "range";
      slider.id = inputId;
      slider.name = "value";
      slider.min = String(spec.min || 0);
      slider.max = String(spec.max);
      slider.step = "1";
      slider.value = String(parameter.value);
      form.append(slider);

      const value = document.createElement("output");
      value.htmlFor = inputId;
      value.textContent = `${slider.value} ${spec.unit}`;
      slider.addEventListener("input", () => {
        value.textContent = `${slider.value} ${spec.unit}`;
      });
      form.append(value);

      const actions = document.createElement("div");
      actions.className = "form-actions";
      const confirm = document.createElement("button");
      confirm.className = "primary-button";
      confirm.type = "submit";
      confirm.textContent = "Confirmar";
      actions.append(confirm);
      form.append(actions);
      article.append(form);
      cards.append(article);

      form.addEventListener("submit", async event => {
        event.preventDefault();
        confirm.disabled = true;
        try {
          await apiFetch(`/admin/inspection-parameters/${encodeURIComponent(parameter.key)}`, {
            scope: "backoffice",
            method: "PUT",
            body: JSON.stringify({ value: Number(slider.value) })
          });
          await load(`Se actualizó ${spec.label.toLowerCase()}.`);
        } catch (error) {
          setStatus(error.message, "error");
        } finally {
          confirm.disabled = false;
        }
      });
    });
    cards.hidden = cards.children.length === 0;
    state.hidden = cards.children.length > 0;
    state.textContent = cards.children.length ? "" : "No se pudieron cargar los parámetros.";
    renderHistory();
  }

  async function load(message = "") {
    setStatus(message, message ? "success" : "");
    state.hidden = false;
    state.textContent = "Cargando parámetros…";
    cards.hidden = true;
    try {
      const result = await apiFetch("/admin/inspection-parameters", { scope: "backoffice" });
      parameters = Array.isArray(result) ? result : [];
      render();
    } catch (error) {
      parameters = [];
      cards.replaceChildren();
      historyRows.replaceChildren();
      historyTable.hidden = true;
      state.hidden = false;
      state.textContent = "No se pudieron cargar los parámetros.";
      historyState.hidden = false;
      historyState.textContent = "No se pudo cargar el historial.";
      setStatus(error.message, "error");
    }
  }

  document.querySelector("#refreshInspectionParameters").addEventListener("click", () => load());
  load();
})();
