(function () {
  "use strict";

  const appBase = new URL("../../", document.currentScript.src);
  const find = (id) => document.getElementById(id);
  const formatCount = (value) => value.suppressed ? "Dato reservado" : Number(value.count).toLocaleString("es-UY");
  const formatDay = (value) => /^\d{4}-\d{2}-\d{2}$/.test(value || "")
    ? `${value.slice(8)}/${value.slice(5, 7)}/${value.slice(0, 4)}` : "Sin fecha";
  const formatPeriod = (value) => /^\d{4}-\d{2}$/.test(value || "")
    ? `${value.slice(5)}/${value.slice(0, 4)}` : "Sin período";

  async function publicFetch(path) {
    let response;
    try {
      response = await fetch(new URL(`api/public/${path}`, appBase), {
        headers: { Accept: "application/json" }, credentials: "omit", cache: "no-store"
      });
    } catch {
      throw new Error("No se pudo conectar con el servicio. Intentá de nuevo en unos minutos.");
    }
    if (!response.ok) {
      const data = await response.json().catch(() => ({}));
      throw new Error([400, 404].includes(response.status) && data.message
        ? data.message : "El servicio no está disponible. Intentá de nuevo en unos minutos.");
    }
    try {
      return await response.json();
    } catch {
      throw new Error("No se pudo leer la respuesta del servicio. Intentá de nuevo.");
    }
  }

  function status(id, message, type = "") {
    find(id).textContent = message;
    find(id).className = `status-message ${type}`;
  }

  if (find("permitForm")) {
    let revision = 0;
    const summaries = {
      VALID: ["Vigentes", "Todos los permisos registrados están vigentes a la fecha de consulta."],
      EXPIRED: ["Con permisos vencidos", "Al menos uno de los permisos registrados está vencido."],
      NOT_YET_VALID: ["Con permisos aún no vigentes", "Hay permisos cuya fecha de inicio todavía no llegó."],
      NO_PERMITS: ["Sin permisos registrados", "La empresa no tiene vehículos con permisos registrados."]
    };
    find("registrationNumber").addEventListener("input", () => {
      revision++;
      find("permitResult").hidden = true;
      find("permitSubmit").disabled = false;
      status("permitStatus", "");
    });
    find("permitForm").addEventListener("submit", async (event) => {
      event.preventDefault();
      if (!find("permitForm").reportValidity()) return;
      const requestRevision = ++revision;
      const number = find("registrationNumber").value.trim();
      find("permitResult").hidden = true;
      find("permitSubmit").disabled = true;
      status("permitStatus", "Consultando permisos…");
      try {
        const data = await publicFetch(`companies/${encodeURIComponent(number)}/permits`);
        if (requestRevision !== revision) return;
        const summary = summaries[data.permitsStatus];
        if (!summary || typeof data.enabled !== "boolean") throw new Error("El servicio devolvió un estado desconocido.");
        find("permitResultTitle").textContent = `Resultado del RUT ${number}`;
        find("companyState").textContent = data.enabled ? "Habilitada" : "No habilitada";
        find("companyState").className = data.enabled ? "public-positive" : "public-negative";
        find("permitsState").textContent = summary[0];
        find("permitsState").className = data.permitsStatus === "VALID" ? "public-positive" : "public-negative";
        find("permitSummary").textContent = summary[1];
        find("permitResult").hidden = false;
        status("permitStatus", "Consulta completada.", "success");
      } catch (error) {
        if (requestRevision === revision) status("permitStatus", error.message, "error");
      } finally {
        if (requestRevision === revision) find("permitSubmit").disabled = false;
      }
    });
  }

  if (find("statisticsForm")) {
    const currentYear = new Intl.DateTimeFormat("en", { year: "numeric", timeZone: "America/Montevideo" }).format(new Date());
    find("statisticsYear").value = currentYear;
    find("statisticsYear").max = currentYear;
    let revision = 0;
    find("statisticsYear").addEventListener("input", () => {
      revision++;
      find("statisticsResult").hidden = true;
      find("statisticsSubmit").disabled = false;
      status("statisticsStatus", "");
    });
    async function loadStatistics(event) {
      if (event) event.preventDefault();
      if (!find("statisticsForm").reportValidity()) return;
      const requestRevision = ++revision;
      find("statisticsResult").hidden = true;
      find("statisticsSubmit").disabled = true;
      status("statisticsStatus", "Consultando cifras…");
      try {
        const data = await publicFetch(`statistics?year=${encodeURIComponent(find("statisticsYear").value)}`);
        if (requestRevision !== revision) return;
        find("snapshotDate").textContent = `Fecha de consulta: ${formatDay(data.snapshotDate)}. Horario de Uruguay.`;
        find("enabledCompanies").textContent = formatCount(data.enabledCompanies);
        find("enabledVehicles").textContent = formatCount(data.enabledVehicles);
        find("tripsCaption").textContent = `Viajes realizados por mes — ${data.year}`;
        find("completedTrips").replaceChildren();
        for (const month of data.completedTrips) {
          const row = document.createElement("tr");
          const period = document.createElement("th");
          period.scope = "row";
          period.textContent = formatPeriod(month.period);
          const count = document.createElement("td");
          count.textContent = formatCount(month);
          row.append(period, count);
          find("completedTrips").append(row);
        }
        if (!data.completedTrips.length) {
          const row = document.createElement("tr");
          const cell = document.createElement("td");
          cell.colSpan = 2;
          cell.textContent = "Todavía no hay meses cerrados para el año seleccionado.";
          row.append(cell);
          find("completedTrips").append(row);
        }
        find("statisticsResult").hidden = false;
        status("statisticsStatus", "Cifras consultadas. Los grupos pequeños se mantienen reservados.", "success");
      } catch (error) {
        if (requestRevision === revision) status("statisticsStatus", error.message, "error");
      } finally {
        if (requestRevision === revision) find("statisticsSubmit").disabled = false;
      }
    }
    find("statisticsForm").addEventListener("submit", loadStatistics);
    loadStatistics();
  }
})();
