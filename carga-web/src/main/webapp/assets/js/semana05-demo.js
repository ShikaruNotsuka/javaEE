(function () {
  "use strict";
  const failure = (message, status = 400, code = null) => {
    const err = new window.CargaApi.ApiError(message, status, code ? { error: code, message } : null);
    if (code) err.code = code;
    throw err;
  };
  function seed(data) {
    if (!Array.isArray(data.week05Nodes)) data.week05Nodes = [
      { id: 101, name: "GPS demo", nodeType: "TRACKING", active: true, vehicleId: 1, baseUrl: null, lastSeenAt: new Date().toISOString() },
      { id: 102, name: "Balanza demo", nodeType: "SCALE", active: true, vehicleId: null, baseUrl: "http://carga-mocks:8081", lastSeenAt: null }
    ];
    if (!Array.isArray(data.week05Trips)) {
      const now = new Date();
      const at = hours => new Date(now.getTime() + hours * 3600000).toISOString();
      const source = data.companies[0];
      const company = { id: source?.id || 1, tradeName: source?.tradeName || source?.commercialName || "Transportes Demo", registrationNumber: source?.registrationNumber || source?.rut || "210000000019", active: true };
      data.week05Trips = [
        { id: 2, status: "IN_PROGRESS", company, vehicle: { id: 2, licensePlate: "STU 5678" }, guide: { id: 102, origin: "Paysandú", destination: "Montevideo", clientIndustry: "Granos", cargoVolume: 28, guideAt: at(-6) }, startedAt: at(-5), finishedAt: null },
        { id: 1, status: "ASSIGNED", company, vehicle: { id: 1, licensePlate: "SAB 1234" }, guide: { id: 101, origin: "Montevideo", destination: "Salto", clientIndustry: "Forestal", cargoVolume: 22, guideAt: at(2) }, startedAt: null, finishedAt: null },
        { id: 3, status: "FINISHED", company, vehicle: { id: 3, licensePlate: "SCD 9012" }, guide: { id: 103, origin: "Rivera", destination: "Canelones", clientIndustry: "General", cargoVolume: 30, guideAt: at(-30) }, startedAt: at(-29), finishedAt: at(-20) }
      ];
    }
    if (!Array.isArray(data.week05Cases)) {
      const now = new Date();
      const at = hours => new Date(now.getTime() + hours * 3600000).toISOString();
      const source = data.companies[0] || {};
      const demoCompany = {
        id: source.id || 1,
        legalName: source.legalName || "Transportes Demo S.A.",
        commercialName: source.commercialName || source.tradeName || "Transportes Demo",
        rut: source.rut || source.registrationNumber || "210000000019"
      };
      data.week05Cases = [
        {
          id: 501,
          caseType: "OVERWEIGHT",
          status: "DETECTED",
          description: "Exceso de peso detectado en balanza BAL-R3-KM92: medido 50000 kg vs máximo permitido 45000 kg.",
          originatedAt: at(-5),
          vehicleId: 2,
          licensePlate: "STU 5678",
          companyName: demoCompany.legalName,
          tripId: 2,
          weighingId: 1,
          trackingPositionId: null,
          tripEventId: null,
          vehicle: { id: 2, licensePlate: "STU 5678", brand: "Scania", model: "R450", maxAllowedWeightKg: 45000, itvValidUntil: "2027-06-30", status: "ACTIVE" },
          company: demoCompany,
          trip: { id: 2, status: "IN_PROGRESS", originAddress: "Paysandú", destinationAddress: "Montevideo", cargoType: "Granos", declaredWeightKg: 28000 },
          weighing: { id: 1, scaleCode: "BAL-R3-KM92", measuredWeightKg: 50000, weighedAt: at(-5), source: "SCALE" },
          trackingPosition: null,
          tripEvent: null,
          actions: [
            { id: 1001, actionType: "DETECTED", description: "Exceso de peso detectado en balanza BAL-R3-KM92: medido 50000 kg vs máximo permitido 45000 kg.", createdAt: at(-5), actorEmail: null }
          ],
          resolution: null
        },
        {
          id: 502,
          caseType: "EXPIRED_PERMIT",
          status: "DETECTED",
          description: "Vehículo SAB 1234 con ITV vencida (2025-10-15) en circulación.",
          originatedAt: at(-12),
          vehicleId: 1,
          licensePlate: "SAB 1234",
          companyName: demoCompany.legalName,
          tripId: 1,
          weighingId: null,
          trackingPositionId: 11,
          tripEventId: null,
          vehicle: { id: 1, licensePlate: "SAB 1234", brand: "Volvo", model: "FH 540", maxAllowedWeightKg: 45000, itvValidUntil: "2025-10-15", status: "ACTIVE" },
          company: demoCompany,
          trip: { id: 1, status: "ASSIGNED", originAddress: "Montevideo", destinationAddress: "Salto", cargoType: "Forestal", declaredWeightKg: 22000 },
          weighing: null,
          trackingPosition: { id: 11, latitude: -34.88, longitude: -56.16, speedKmh: 72.5, recordedAt: at(-12), source: "TRACKING" },
          tripEvent: null,
          actions: [
            { id: 1002, actionType: "DETECTED", description: "Vehículo SAB 1234 con ITV vencida (2025-10-15) en circulación.", createdAt: at(-12), actorEmail: null }
          ],
          resolution: null
        },
        {
          id: 503,
          caseType: "UNDECLARED_TRIP",
          status: "DISMISSED",
          description: "Lectura en balanza BAL-R5-KM45 sin guía de viaje activa.",
          originatedAt: at(-36),
          vehicleId: 3,
          licensePlate: "SCD 9012",
          companyName: demoCompany.legalName,
          tripId: null,
          weighingId: 2,
          trackingPositionId: null,
          tripEventId: null,
          vehicle: { id: 3, licensePlate: "SCD 9012", brand: "Mercedes-Benz", model: "Actros 2651", maxAllowedWeightKg: 42000, itvValidUntil: "2027-03-15", status: "ACTIVE" },
          company: demoCompany,
          trip: null,
          weighing: { id: 2, scaleCode: "BAL-R5-KM45", measuredWeightKg: 18400, weighedAt: at(-36), source: "SCALE" },
          trackingPosition: null,
          tripEvent: null,
          actions: [
            { id: 1003, actionType: "DETECTED", description: "Lectura en balanza BAL-R5-KM45 sin guía de viaje activa.", createdAt: at(-36), actorEmail: null },
            { id: 1004, actionType: "DISMISSED", description: "Caso desestimado por funcionario. Motivo: Traslado en vacío autorizado por control de ruta.", createdAt: at(-24), actorEmail: "funcionario@demo.carga.uy" }
          ],
          resolution: {
            id: 201,
            decision: "DISMISSED",
            reason: "Traslado en vacío autorizado por control de ruta.",
            resolvedAt: at(-24),
            resolvedById: 30,
            resolvedByEmail: "funcionario@demo.carga.uy",
            resolvedByName: "funcionario@demo.carga.uy"
          }
        },
        {
          id: 504,
          caseType: "ROUTE_DEVIATION",
          status: "DETECTED",
          evidence: "Desvio de ruta detectado para el vehiculo FISC 1801 en el viaje #2 (Puerto de Montevideo -> Colonia del Sacramento): posicion GPS (-34.3375, -56.7136) a 38.20 km de la ruta calculada, superando el umbral vigente de 5 km.",
          description: "Desvío de ruta detectado en San José de Mayo (Ruta 3): 38.20 km fuera de la traza autorizada de Ruta 1 (umbral vigente: 5 km).",
          originatedAt: at(-2),
          vehicleId: 2,
          licensePlate: "FISC 1801",
          companyName: demoCompany.legalName,
          tripId: 2,
          weighingId: null,
          trackingPositionId: 14,
          tripEventId: null,
          vehicle: { id: 2, licensePlate: "FISC 1801", brand: "Scania", model: "G410", maxAllowedWeightKg: 40000, itvValidUntil: "2027-06-30", status: "ACTIVE" },
          company: demoCompany,
          trip: {
            id: 2,
            status: "IN_PROGRESS",
            origin: "Puerto de Montevideo",
            destination: "Colonia del Sacramento",
            originAddress: "Puerto de Montevideo",
            destinationAddress: "Colonia del Sacramento",
            cargoType: "Granos",
            declaredWeightKg: 18000,
            routePolyline: "[[-34.8833,-56.1667],[-34.7611,-56.3775],[-34.6750,-56.6180],[-34.3375,-57.2314],[-34.4626,-57.8398]]",
            positionsHistory: [
              { id: 11, nodeName: "GPS demo fiscalización", latitude: -34.8833, longitude: -56.1667, recordedAt: at(-3) },
              { id: 12, nodeName: "GPS demo fiscalización", latitude: -34.7611, longitude: -56.3775, recordedAt: at(-2.6) },
              { id: 13, nodeName: "GPS demo fiscalización", latitude: -34.6750, longitude: -56.6180, recordedAt: at(-2.3) },
              { id: 14, nodeName: "GPS demo fiscalización", latitude: -34.3375, longitude: -56.7136, recordedAt: at(-2) }
            ]
          },
          weighing: null,
          trackingPosition: { id: 14, nodeName: "GPS demo fiscalización", latitude: -34.3375, longitude: -56.7136, recordedAt: at(-2), source: "TRACKING" },
          tripEvent: null,
          actions: [
            { id: 1005, actionType: "DETECTED", description: "Detección automática CU-18c (desvío de ruta): 38.20 km de desvío respecto a Ruta 1.", createdAt: at(-2), actorEmail: null }
          ],
          resolution: null
        }
      ];
    }
    if (!Array.isArray(data.week05InspectionVehicles)) {
      data.week05InspectionVehicles = [
        { id: 8, companyId: 1, companyName: "Transportes Demo S.A.", licensePlate: "FISC 0801",
          vehicleStatus: "PERMIT_VALID", permitStartOn: "2026-01-01", permitExpiresOn: "2027-01-01",
          itvExpiresOn: "2027-01-01", itvValid: true, openCaseCount: 1 },
        { id: 9, companyId: 1, companyName: "Transportes Demo S.A.", licensePlate: "FISC 0901",
          vehicleStatus: "PERMIT_VALID", permitStartOn: "2026-01-01", permitExpiresOn: "2027-01-01",
          itvExpiresOn: "2025-10-15", itvValid: false, openCaseCount: 1 },
        { id: 10, companyId: 1, companyName: "Transportes Demo S.A.", licensePlate: "FISC 1001",
          vehicleStatus: "PERMIT_VALID", permitStartOn: "2026-01-01", permitExpiresOn: "2027-01-01",
          itvExpiresOn: "2027-01-01", itvValid: true, openCaseCount: 1 }
      ];
    }
    if (!Array.isArray(data.week05InspectionParameters)) {
      data.week05InspectionParameters = [
        { key: "OVERWEIGHT_TOLERANCE_KG", name: "Tolerancia de exceso de carga",
          description: "Umbral adicional permitido antes de registrar exceso de carga (CU-08).",
          value: 0, unit: "kg", minValue: 0, maxValue: 45000, history: [] },
        { key: "ROUTE_DEVIATION_TOLERANCE_KM", name: "Tolerancia de desvío de ruta",
          description: "Distancia máxima de desvío parametrizable (CU-18).",
          value: 0, unit: "km", minValue: 0, maxValue: 571, history: [] }
      ];
    }
  }
  function credential(id) {
    // Ephemeral demo secret. It is returned once and never added to persisted state.
    const bytes = new Uint8Array(32); crypto.getRandomValues(bytes);
    const secret = btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
    return `${id}.${secret}`;
  }
  function nodeData(payload, nodes, id) {
    const name = String(payload.name || "").trim();
    if (!name) failure("El nombre es obligatorio.");
    if (nodes.some(node => node.id !== id && node.name.toLowerCase() === name.toLowerCase())) failure("Ya existe un nodo con ese nombre.", 409);
    if (!["SCALE", "TRACKING"].includes(payload.nodeType)) failure("El tipo de nodo no es válido.");
    return { id, name, nodeType: payload.nodeType, active: payload.active !== false, baseUrl: payload.baseUrl || null, vehicleId: payload.vehicleId || null };
  }
  function request(path, method, params, options, data) {
    seed(data);
    if (path === "/monitoring/trips" && method === "GET") {
      const rank = { IN_PROGRESS: 0, ASSIGNED: 1, FINISHED: 2 };
      const items = data.week05Trips.filter(trip => (!params.get("status") || trip.status === params.get("status"))
        && (!params.get("companyId") || String(trip.company.id) === params.get("companyId"))
        && (!params.get("from") || new Date(trip.guide.guideAt) >= new Date(`${params.get("from")}T00:00:00-03:00`))
        && (!params.get("to") || new Date(trip.guide.guideAt) <= new Date(`${params.get("to")}T23:59:59.999-03:00`)))
        .sort((a, b) => rank[a.status] - rank[b.status] || new Date(b.guide.guideAt) - new Date(a.guide.guideAt) || b.id - a.id);
      const page = Number(params.get("page") || 0); const size = Number(params.get("size") || 20);
      return { items: items.slice(page * size, (page + 1) * size), page, size, total: items.length };
    }
    const tripMatch = path.match(/^\/monitoring\/trips\/(\d+)$/);
    if (tripMatch && method === "GET") {
      const trip = data.week05Trips.find(value => value.id === Number(tripMatch[1]));
      if (!trip) failure("No se encontró el viaje solicitado.", 404);
      const events = [];
      if (trip.startedAt) events.push({ id: `demo-start-${trip.id}`, type: "TRIP_START", eventAt: trip.startedAt, volume: null, description: "Inicio de recorrido", photoUrl: null });
      if (trip.finishedAt) events.push({ id: `demo-end-${trip.id}`, type: "TRIP_END", eventAt: trip.finishedAt, volume: null, description: "Entrega completada", photoUrl: null });
      return { trip, events,
        weighings: trip.startedAt ? [{ id: 1, nodeId: 102, nodeName: "Balanza demo", tollName: "Peaje demo", recordedWeight: 50000, recordedAt: trip.startedAt }] : [],
        lastPosition: trip.startedAt ? { id: 1, nodeId: 101, nodeName: "GPS demo", latitude: -34.88, longitude: -56.16, recordedAt: trip.finishedAt || new Date().toISOString() } : null,
        cases: trip.id === 2 ? [{ id: 501, caseType: "EXCESS_WEIGHT", status: "DETECTED", evidence: "Pesaje superior a la carga permitida (dato de prueba).", originatedAt: trip.startedAt, deadlineAt: null }] : [] };
    }
    if (path === "/admin/nodos" && method === "GET") return data.week05Nodes;
    if (path === "/admin/nodos/active-trips" && method === "GET") {
      return [
        {
          tripId: 2,
          vehicleId: 2,
          licensePlate: "FISC 1801",
          companyName: "Transportes Demo",
          origin: "Puerto de Montevideo",
          destination: "Colonia del Sacramento",
          nodeId: 101,
          nodeName: "GPS demo",
          routePolyline: "[[-34.8833,-56.1667],[-34.7611,-56.3775],[-34.6750,-56.6180],[-34.3375,-57.2314],[-34.4626,-57.8398]]",
          positions: [
            { id: 11, nodeId: 101, nodeName: "GPS demo", latitude: -34.8833, longitude: -56.1667, recordedAt: new Date(Date.now() - 1800000).toISOString() },
            { id: 12, nodeId: 101, nodeName: "GPS demo", latitude: -34.7611, longitude: -56.3775, recordedAt: new Date(Date.now() - 1200000).toISOString() },
            { id: 13, nodeId: 101, nodeName: "GPS demo", latitude: -34.6750, longitude: -56.6180, recordedAt: new Date(Date.now() - 600000).toISOString() },
            { id: 14, nodeId: 101, nodeName: "GPS demo", latitude: -34.3375, longitude: -56.7136, recordedAt: new Date().toISOString() }
          ],
          lastPosition: { id: 14, nodeId: 101, nodeName: "GPS demo", latitude: -34.3375, longitude: -56.7136, recordedAt: new Date().toISOString() }
        }
      ];
    }
    if (path === "/admin/nodos" && method === "POST") {
      const id = Math.max(100, ...data.week05Nodes.map(node => node.id)) + 1;
      const node = { ...nodeData(JSON.parse(options.body || "{}"), data.week05Nodes, id), lastSeenAt: null };
      data.week05Nodes.push(node);
      return { node, credential: credential(id) };
    }
    const nodeMatch = path.match(/^\/admin\/nodos\/(\d+)(?:\/(estado|credencial))?$/);
    if (nodeMatch) {
      const node = data.week05Nodes.find(value => value.id === Number(nodeMatch[1]));
      if (!node) failure("No se encontró el nodo solicitado.", 404);
      if (!nodeMatch[2] && method === "PUT") {
        Object.assign(node, nodeData(JSON.parse(options.body || "{}"), data.week05Nodes, node.id));
        return node;
      }
      if (nodeMatch[2] === "estado" && method === "PUT") {
        node.active = Boolean(JSON.parse(options.body).active); return node;
      }
      if (nodeMatch[2] === "credencial" && method === "POST") return { node, credential: credential(node.id) };
    }
    if (path === "/admin/inspection-parameters" && method === "GET") {
      return data.week05InspectionParameters;
    }
    const parameterMatch = path.match(/^\/admin\/inspection-parameters\/([A-Z_]+)$/);
    if (parameterMatch && method === "PUT") {
      const parameter = data.week05InspectionParameters.find(item => item.key === parameterMatch[1]);
      if (!parameter) failure("Parámetro de fiscalización no encontrado.", 404, "PARAMETER_NOT_FOUND");
      const payload = JSON.parse(options.body || "{}");
      const value = Number(payload.value);
      if (!Number.isFinite(value) || value < parameter.minValue || value > parameter.maxValue) {
        failure(`El valor debe estar entre ${parameter.minValue} y ${parameter.maxValue} ${parameter.unit}.`, 400, "PARAMETER_OUT_OF_RANGE");
      }
      const previousValue = parameter.value;
      const now = new Date().toISOString();
      parameter.value = value;
      parameter.validFrom = now;
      parameter.changedByEmail = "admin@cargauy.uy";
      parameter.history.unshift({
        id: Date.now(),
        key: parameter.key,
        value,
        previousValue,
        unit: parameter.unit,
        validFrom: now,
        validUntil: null,
        active: true,
        changedByUserId: 2,
        changedByEmail: "admin@cargauy.uy"
      });
      return parameter;
    }
    if (path === "/inspection/vehicles" && method === "GET") {
      const fields = {
        company: "companyName",
        plate: "licensePlate",
        permitstart: "permitStartOn",
        permitend: "permitExpiresOn",
        status: "vehicleStatus",
        itv: "itvValid",
        opencases: "openCaseCount"
      };
      const [field, direction] = String(params.get("sort") || "company:asc").split(":");
      const property = fields[field] || fields.company;
      const sign = direction === "desc" ? -1 : 1;
      return [...data.week05InspectionVehicles].sort((a, b) => {
        const left = a[property]; const right = b[property];
        return (left < right ? -1 : left > right ? 1 : 0) * sign;
      });
    }
    if (path === "/inspection-cases" && method === "GET") {
      return data.week05Cases
        .filter(item => (!params.get("status") || item.status === params.get("status"))
          && (!params.get("caseType") || item.caseType === params.get("caseType"))
          && (!params.get("vehicleId") || String(item.vehicleId) === params.get("vehicleId")))
        .sort((a, b) => new Date(b.originatedAt) - new Date(a.originatedAt) || b.id - a.id);
    }
    const caseMatch = path.match(/^\/inspection-cases\/(\d+)(?:\/(confirm|dismiss))?$/);
    if (caseMatch) {
      const target = data.week05Cases.find(item => item.id === Number(caseMatch[1]));
      if (!target) failure("Caso de fiscalización no encontrado", 404, "CASE_NOT_FOUND");
      if (!caseMatch[2] && method === "GET") {
        return target;
      }
      if ((caseMatch[2] === "confirm" || caseMatch[2] === "dismiss") && method === "POST") {
        if (target.status === "CONFIRMED" || target.status === "DISMISSED" || target.resolution) {
          failure("El caso de fiscalización ya fue resuelto", 409, "CASE_ALREADY_RESOLVED");
        }
        const payload = options.body ? JSON.parse(options.body) : {};
        const reason = payload && payload.reason != null ? String(payload.reason).trim() : "";
        if (reason.length > 1000) {
          failure("El motivo no puede superar los 1000 caracteres", 400, "INVALID_REASON");
        }
        const decision = caseMatch[2] === "confirm" ? "CONFIRMED" : "DISMISSED";
        const now = new Date().toISOString();
        target.status = decision;
        target.resolution = {
          id: Date.now(),
          decision,
          reason: reason || null,
          resolvedAt: now,
          resolvedById: 30,
          resolvedByEmail: "funcionario@demo.carga.uy",
          resolvedByName: "funcionario@demo.carga.uy"
        };
        const label = decision === "CONFIRMED"
          ? "Infracción confirmada por funcionario"
          : "Caso desestimado por funcionario";
        target.actions.push({
          id: Date.now() + 1,
          actionType: decision,
          description: reason ? `${label}. Motivo: ${reason}` : `${label}.`,
          createdAt: now,
          actorEmail: "funcionario@demo.carga.uy"
        });
        return target;
      }
    }
    failure("Esta operación no está disponible en los datos de prueba.", 405);
  }
  window.CargaWeek05Demo = Object.freeze({
    handles: path => path === "/admin/nodos"
      || path === "/admin/nodos/active-trips"
      || /^\/admin\/nodos\/\d+(?:\/(estado|credencial))?$/.test(path)
      || path === "/admin/inspection-parameters"
      || /^\/admin\/inspection-parameters\/[A-Z_]+$/.test(path)
      || path === "/inspection/vehicles"
      || /^\/monitoring\/trips(?:\/\d+)?$/.test(path)
      || path === "/inspection-cases"
      || /^\/inspection-cases\/\d+(?:\/(confirm|dismiss))?$/.test(path),
    request
  });
})();
