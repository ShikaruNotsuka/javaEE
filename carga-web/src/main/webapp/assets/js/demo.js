(function () {
  "use strict";

  const base = new URL("../../", document.currentScript.src);
  const dataKey = `carga.uy:${base.pathname}:demo`;

  function seed() {
    const validYear = new Date().getUTCFullYear() + 1;
    return {
      vehicles: [
        { id: 1, plate: "SAB 1234", brand: "Volvo", model: "FH", weight: 8200, capacity: 30,
          permit: "P-001", itvExpiresOn: `${validYear}-06-30`, permitStartOn: "2020-01-01", permitExpiresOn: `${validYear}-09-30` },
        { id: 2, plate: "STU 5678", brand: "Scania", model: "R 450", weight: 8500, capacity: 35,
          permit: "P-002", itvExpiresOn: `${validYear}-04-30`, permitStartOn: "2020-01-01", permitExpiresOn: `${validYear}-08-31` },
        { id: 3, plate: "SCD 9012", brand: "Mercedes", model: "Actros", weight: 9000, capacity: 40,
          permit: "P-003", itvExpiresOn: `${validYear}-06-30`, permitStartOn: "2020-01-01", permitExpiresOn: `${validYear}-09-30` }
      ],
      drivers: [
        { id: 11, name: "Ana Pérez", email: "ana.perez@ejemplo.uy", nationalId: "41112223", active: true },
        { id: 12, name: "Diego Rodríguez", email: "diego.rodriguez@ejemplo.uy", nationalId: "42223334", active: true },
        { id: 13, name: "Sofía Silva", email: "sofia.silva@ejemplo.uy", nationalId: "43334445", active: true }
      ],
      directoryUsers: [
        { id: 1, nationalId: "12345678", email: "responsable@ejemplo.uy", name: "Responsable Demo", active: true, roles: ["RESPONSIBLE"], companyId: 1, createdAt: "2026-10-15T10:00:00-03:00" },
        { id: 2, nationalId: "00000001", email: "admin@cargauy.uy", name: "Admin Principal", active: true, roles: ["ADMINISTRATOR"], companyId: null, createdAt: "2026-10-10T09:00:00-03:00" },
        { id: 3, nationalId: "30001112", email: "funcionario@cargauy.uy", name: "Funcionario Demo", active: true, roles: ["OFFICIAL"], companyId: null, createdAt: "2026-10-12T11:30:00-03:00" },
        { id: 4, nationalId: "30002223", email: "autoridad@cargauy.uy", name: "Autoridad Demo", active: true, roles: ["AUTHORITY"], companyId: null, createdAt: "2026-10-12T12:00:00-03:00" },
        { id: 11, nationalId: "41112223", email: "ana.perez@ejemplo.uy", name: "Ana Pérez", active: true, roles: ["DRIVER"], companyId: 1, createdAt: "2026-10-16T08:00:00-03:00" },
        { id: 12, nationalId: "42223334", email: "diego.rodriguez@ejemplo.uy", name: "Diego Rodríguez", active: true, roles: ["DRIVER"], companyId: 1, createdAt: "2026-10-16T08:30:00-03:00" },
        { id: 13, nationalId: "43334445", email: "sofia.silva@ejemplo.uy", name: "Sofía Silva", active: true, roles: ["DRIVER"], companyId: 1, createdAt: "2026-10-16T09:00:00-03:00" },
        { id: 14, nationalId: "45556667", email: "martin.gomez@ejemplo.uy", name: "Martín Gómez", active: true, roles: [], companyId: null, createdAt: "2026-10-25T14:00:00-03:00" },
        { id: 15, nationalId: "46667778", email: "lucia.fernandez@ejemplo.uy", name: "Lucía Fernández", active: true, roles: [], companyId: null, createdAt: "2026-10-26T15:00:00-03:00" },
        { id: 16, nationalId: "49998887", email: "chofer.otra@ejemplo.uy", name: "Carlos Méndez (Otra empresa)", active: true, roles: ["DRIVER"], companyId: 99, createdAt: "2026-10-20T10:00:00-03:00" }
      ],
      trips: [
        { id: 1, guide: { id: 101, origin: "Montevideo", destination: "Salto", clientIndustry: "Forestal", cargoVolume: 22, guideAt: `${validYear}-05-10T08:00` },
          vehicle: { id: 1, plate: "SAB 1234" }, driver: { id: 11, name: "Ana Pérez" }, status: "ASSIGNED" },
        { id: 2, guide: { id: 102, origin: "Paysandú", destination: "Montevideo", clientIndustry: "Granos", cargoVolume: 28, guideAt: `${validYear}-05-11T09:30` },
          vehicle: { id: 2, plate: "STU 5678" }, driver: { id: 12, name: "Diego Rodríguez" }, status: "IN_PROGRESS" },
        { id: 3, guide: { id: 103, origin: "Rivera", destination: "Canelones", clientIndustry: "Celulosa", cargoVolume: 18, guideAt: `${validYear}-05-01T07:00` },
          vehicle: { id: 1, plate: "SAB 1234" }, driver: { id: 11, name: "Ana Pérez" }, status: "FINISHED" }
      ],
      tripEvents: {
        "1": [],
        "2": [
          { id: "evt-demo-1", tripId: 2, type: "TRIP_START", eventAt: "2026-10-30T09:35:00-03:00", payload: null, description: "Salida desde planta Paysandú" },
          { id: "evt-demo-2", tripId: 2, type: "INCIDENT", eventAt: "2026-10-30T11:20:00-03:00", payload: null, description: "Demora por control en ruta 3" }
        ],
        "3": [
          { id: "evt-demo-3", tripId: 3, type: "TRIP_START", eventAt: "2026-10-28T07:05:00-03:00", payload: null, description: "Inicio de recorrido" },
          { id: "evt-demo-4", tripId: 3, type: "TRIP_END", eventAt: "2026-10-28T14:40:00-03:00", payload: null, description: "Entrega completada en Canelones" }
        ]
      },
      companyApplications: [
        { id: 1, rut: "210000000019", legalName: "Transportes Demo S.A.", commercialName: "Transportes Demo",
          address: "Av. Libertador 1234, Montevideo", status: "APPROVED", applicantUserId: 1,
          createdAt: "2026-10-15T10:15:00-03:00", resolvedAt: "2026-10-15T12:00:00-03:00", rejectionReason: null },
        { id: 2, rut: "214455660018", legalName: "Logística del Litoral S.R.L.", commercialName: "Litoral Cargo",
          address: "Ruta 3 Km 378, Paysandú", status: "PENDING", applicantUserId: 20,
          createdAt: "2026-10-29T16:20:00-03:00", resolvedAt: null, rejectionReason: null },
        { id: 3, rut: "219988770011", legalName: "Cargas del Sur S.A.", commercialName: "SurExpress",
          address: "Camino Maldonado 4500, Montevideo", status: "REJECTED", applicantUserId: 21,
          createdAt: "2026-10-24T09:10:00-03:00", resolvedAt: "2026-10-25T11:00:00-03:00",
          rejectionReason: "El número de RUT ingresado no coincide con el certificado de DGI adjunto." }
      ],
      companies: [
        { id: 1, applicationId: 1, rut: "210000000019", registrationNumber: "210000000019",
          legalName: "Transportes Demo S.A.", commercialName: "Transportes Demo", tradeName: "Transportes Demo",
          address: "Av. Libertador 1234, Montevideo", active: true, createdAt: "2026-10-15T12:00:00-03:00" }
      ],
      auditLogs: [
        { id: 1, action: "USER_CREATED", entityType: "USER", entityId: 3, performedBy: "admin@cargauy.uy",
          performedAt: "2026-10-12T11:30:00-03:00", details: "Usuario funcionario@cargauy.uy creado con roles: OFFICIAL" },
        { id: 2, action: "APPROVE_COMPANY_APPLICATION", entityType: "COMPANY_APPLICATION", entityId: 1, performedBy: "funcionario@cargauy.uy",
          performedAt: "2026-10-15T12:00:00-03:00", details: "Solicitud para RUT 210000000019 resuelta como APPROVED" },
        { id: 3, action: "LINK_DRIVER", entityType: "COMPANY", entityId: 1, performedBy: "responsable@ejemplo.uy",
          performedAt: "2026-10-16T08:00:00-03:00", details: "Chofer ana.perez@ejemplo.uy (CI 41112223) vinculado a la empresa Transportes Demo S.A." }
      ],
      nextId: 30
    };
  }

  function readData() {
    const stored = sessionStorage.getItem(dataKey);
    if (!stored) {
      return seed();
    }
    const parsed = JSON.parse(stored);
    const defaults = seed();
    return {
      ...defaults,
      ...parsed,
      drivers: Array.isArray(parsed.drivers) ? parsed.drivers : defaults.drivers,
      directoryUsers: Array.isArray(parsed.directoryUsers) ? parsed.directoryUsers : defaults.directoryUsers,
      companyApplications: Array.isArray(parsed.companyApplications) ? parsed.companyApplications : defaults.companyApplications,
      companies: Array.isArray(parsed.companies) ? parsed.companies : defaults.companies,
      auditLogs: Array.isArray(parsed.auditLogs) ? parsed.auditLogs : defaults.auditLogs,
      tripEvents: parsed.tripEvents || defaults.tripEvents
    };
  }

  function persist(data) {
    sessionStorage.setItem(dataKey, JSON.stringify(data));
  }

  function start(rolePreset = "RESPONSIBLE") {
    persist(readData());
    const presets = {
      RESPONSIBLE: { id: 1, nationalId: "12345678", email: "responsable@ejemplo.uy", active: true, roles: ["RESPONSIBLE"], companyId: 1 },
      OFFICIAL: { id: 3, nationalId: "30001112", email: "funcionario@cargauy.uy", active: true, roles: ["OFFICIAL"], companyId: null },
      CITIZEN: { id: 25, nationalId: "47778889", email: "nuevo@ejemplo.uy", active: true, roles: [], companyId: null },
      ADMINISTRATOR: { id: 2, nationalId: "00000001", email: "admin@cargauy.uy", active: true, roles: ["ADMINISTRATOR"], companyId: null },
      AUTHORITY: { id: 4, nationalId: "30002223", email: "autoridad@cargauy.uy", active: true, roles: ["AUTHORITY"], companyId: null }
    };
    const user = presets[rolePreset] || presets.RESPONSIBLE;
    return { token: "demo-local-only", user };
  }

  async function request(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const data = readData();
    const parsedUrl = new URL(path, "https://demo.local");
    const pathname = parsedUrl.pathname;
    const params = parsedUrl.searchParams;

    if (window.CargaWeek05Demo && window.CargaWeek05Demo.handles(pathname)) {
      const result = window.CargaWeek05Demo.request(pathname, method, params, options, data);
      persist(data);
      return structuredClone(result);
    }

    // 1. Choferes de la empresa (GET / POST / DELETE)
    if (pathname === "/empresa/choferes" && method === "GET") {
      return structuredClone(data.drivers);
    }
    if ((pathname === "/empresa/choferes" || pathname === "/company-applications/drivers/link") && method === "POST") {
      const payload = JSON.parse(options.body || "{}");
      const rawDoc = String(payload.nationalId || payload.document || "").trim();
      if (!rawDoc) {
        throw new window.CargaApi.ApiError("La cédula del chofer es obligatoria.", 400);
      }
      if (data.drivers.some((d) => d.nationalId === rawDoc || d.email === rawDoc)) {
        throw new window.CargaApi.ApiError("El usuario ya pertenece a tu empresa.", 409, "DRIVER_ALREADY_ASSIGNED");
      }
      const dirUser = data.directoryUsers.find((u) => u.nationalId === rawDoc || u.email.toLowerCase() === rawDoc.toLowerCase());
      if (!dirUser) {
        throw new window.CargaApi.ApiError("No existe un usuario registrado con la cédula indicada.", 404, "DRIVER_NOT_FOUND");
      }
      if (!dirUser.active) {
        throw new window.CargaApi.ApiError("La cuenta del usuario indicado está desactivada.", 409, "ACCOUNT_DISABLED");
      }
      if (dirUser.companyId && dirUser.companyId !== 1) {
        throw new window.CargaApi.ApiError("El chofer ya pertenece a otra empresa activa.", 409, "DRIVER_ALREADY_ASSIGNED");
      }
      dirUser.companyId = 1;
      if (!dirUser.roles.includes("DRIVER")) {
        dirUser.roles.push("DRIVER");
      }
      const linked = {
        id: dirUser.id,
        name: dirUser.name || dirUser.email,
        email: dirUser.email,
        nationalId: dirUser.nationalId,
        active: true
      };
      data.drivers.push(linked);
      data.auditLogs.unshift({
        id: data.nextId++,
        action: "LINK_DRIVER",
        entityType: "COMPANY",
        entityId: 1,
        performedBy: "responsable@ejemplo.uy",
        performedAt: new Date().toISOString(),
        details: `Chofer ${linked.email} (CI ${linked.nationalId}) vinculado a la empresa Transportes Demo S.A.`
      });
      persist(data);
      return pathname.endsWith("/link") ? null : structuredClone(linked);
    }

    const unlinkMatch = pathname.match(/^\/(?:empresa\/choferes|company-applications\/drivers)\/(\d+)$/);
    if (unlinkMatch && method === "DELETE") {
      const driverId = Number(unlinkMatch[1]);
      const idx = data.drivers.findIndex((d) => d.id === driverId);
      if (idx === -1) {
        throw new window.CargaApi.ApiError("El chofer no está vinculado a tu empresa.", 404, "DRIVER_NOT_LINKED");
      }
      const hasActiveTrip = data.trips.some((t) => t.driver && t.driver.id === driverId && t.status !== "FINISHED");
      if (hasActiveTrip) {
        throw new window.CargaApi.ApiError("No se puede desvincular al chofer porque tiene un viaje sin terminar.", 409, "DRIVER_HAS_ACTIVE_TRIPS");
      }
      const [removed] = data.drivers.splice(idx, 1);
      const dirUser = data.directoryUsers.find((u) => u.id === driverId);
      if (dirUser) {
        dirUser.companyId = null;
        dirUser.roles = dirUser.roles.filter((r) => r !== "DRIVER");
      }
      data.auditLogs.unshift({
        id: data.nextId++,
        action: "UNLINK_DRIVER",
        entityType: "COMPANY",
        entityId: 1,
        performedBy: "responsable@ejemplo.uy",
        performedAt: new Date().toISOString(),
        details: `Chofer ${removed.email || removed.name} (CI ${removed.nationalId || "-"}) desvinculado de la empresa Transportes Demo S.A.`
      });
      persist(data);
      return null;
    }

    // 2. Viajes y eventos de viaje
    if (pathname === "/empresa/viajes" && method === "POST") {
      const payload = JSON.parse(options.body);
      const vehicle = data.vehicles.find((entry) => entry.id === payload.vehicleId);
      const driver = data.drivers.find((entry) => entry.id === payload.driverId);
      if (!vehicle || !driver) {
        throw new window.CargaApi.ApiError("Seleccioná un vehículo y un chofer de tu empresa.", 400);
      }
      if (data.trips.some((trip) => trip.status !== "FINISHED" && (trip.vehicle.id === vehicle.id || trip.driver.id === driver.id))) {
        throw new window.CargaApi.ApiError("El vehículo o el chofer ya tiene un viaje sin terminar.", 409);
      }
      const id = Math.max(0, ...data.trips.map((trip) => trip.id)) + 1;
      const guideId = Math.max(0, ...data.trips.map((trip) => trip.guide.id)) + 1;
      const { vehicleId, driverId, ...guide } = payload;
      const trip = { id, guide: { id: guideId, ...guide }, vehicle: { id: vehicle.id, plate: vehicle.plate },
        driver: { ...driver }, status: "ASSIGNED" };
      data.trips.unshift(trip);
      data.tripEvents[String(id)] = [];
      persist(data);
      return structuredClone(trip);
    }
    if (pathname === "/empresa/viajes" && method === "GET") {
      return structuredClone(data.trips);
    }
    const tripEventsMatch = pathname.match(/^\/empresa\/viajes\/(\d+)\/(?:eventos|events)$/);
    if (tripEventsMatch && method === "GET") {
      const tripId = Number(tripEventsMatch[1]);
      if (!data.trips.some((t) => t.id === tripId)) {
        throw new window.CargaApi.ApiError("No se encontró el viaje.", 404);
      }
      return structuredClone(data.tripEvents[String(tripId)] || []);
    }

    // 3. Solicitudes de empresa y empresas (W9 / W10)
    if (pathname === "/company-applications/mine" && method === "GET") {
      return structuredClone(data.companyApplications.filter((a) => a.applicantUserId === 25));
    }
    if (pathname === "/company-applications" && method === "POST") {
      const payload = JSON.parse(options.body || "{}");
      if (data.companyApplications.some((a) => a.applicantUserId === 25 && a.status === "PENDING")) {
        throw new window.CargaApi.ApiError("Ya tenés una solicitud de empresa pendiente de revisión.", 409, "PENDING_APPLICATION_EXISTS");
      }
      if (data.companyApplications.some((a) => a.rut === payload.rut && a.status !== "REJECTED")) {
        throw new window.CargaApi.ApiError("Ya existe una empresa o solicitud activa con el RUT indicado.", 409, "ACTIVE_RUT_EXISTS");
      }
      const created = {
        id: data.nextId++,
        rut: String(payload.rut || "").trim(),
        legalName: String(payload.legalName || "").trim(),
        commercialName: String(payload.commercialName || payload.legalName || "").trim(),
        address: String(payload.address || "").trim(),
        status: "PENDING",
        applicantUserId: 25,
        createdAt: new Date().toISOString(),
        resolvedAt: null,
        rejectionReason: null
      };
      data.companyApplications.unshift(created);
      data.auditLogs.unshift({
        id: data.nextId++,
        action: "CREATE_COMPANY_APPLICATION",
        entityType: "COMPANY_APPLICATION",
        entityId: created.id,
        performedBy: "nuevo@ejemplo.uy",
        performedAt: created.createdAt,
        details: `Solicitud de empresa enviada para RUT ${created.rut} (${created.legalName})`
      });
      persist(data);
      return structuredClone(created);
    }
    if (pathname === "/company-applications" && method === "GET") {
      const status = params.get("status");
      const list = status
        ? data.companyApplications.filter((a) => a.status === status)
        : data.companyApplications;
      return structuredClone(list);
    }
    if (pathname === "/company-applications/companies" && method === "GET") {
      return structuredClone(data.companies);
    }
    const reviewMatch = pathname.match(/^\/company-applications\/(\d+)\/review$/);
    if (reviewMatch && method === "PUT") {
      const appId = Number(reviewMatch[1]);
      const app = data.companyApplications.find((a) => a.id === appId);
      if (!app) {
        throw new window.CargaApi.ApiError("Solicitud no encontrada.", 404);
      }
      if (app.status !== "PENDING") {
        throw new window.CargaApi.ApiError("La solicitud ya fue procesada previamente.", 409);
      }
      const payload = JSON.parse(options.body || "{}");
      if (payload.status === "APPROVED") {
        app.status = "APPROVED";
        app.resolvedAt = new Date().toISOString();
        const company = {
          id: data.nextId++,
          applicationId: app.id,
          rut: app.rut,
          registrationNumber: app.rut,
          legalName: app.legalName,
          commercialName: app.commercialName,
          tradeName: app.commercialName,
          address: app.address,
          active: true,
          createdAt: app.resolvedAt
        };
        data.companies.unshift(company);
        data.auditLogs.unshift({
          id: data.nextId++,
          action: "APPROVE_COMPANY_APPLICATION",
          entityType: "COMPANY_APPLICATION",
          entityId: app.id,
          performedBy: "funcionario@cargauy.uy",
          performedAt: app.resolvedAt,
          details: `Solicitud para RUT ${app.rut} resuelta como APPROVED`
        });
      } else if (payload.status === "REJECTED") {
        if (!payload.rejectionReason || !String(payload.rejectionReason).trim()) {
          throw new window.CargaApi.ApiError("El motivo de rechazo es obligatorio.", 400);
        }
        app.status = "REJECTED";
        app.rejectionReason = String(payload.rejectionReason).trim();
        app.resolvedAt = new Date().toISOString();
        data.auditLogs.unshift({
          id: data.nextId++,
          action: "REJECT_COMPANY_APPLICATION",
          entityType: "COMPANY_APPLICATION",
          entityId: app.id,
          performedBy: "funcionario@cargauy.uy",
          performedAt: app.resolvedAt,
          details: `Solicitud para RUT ${app.rut} resuelta como REJECTED (Motivo: ${app.rejectionReason})`
        });
      }
      persist(data);
      return structuredClone(app);
    }

    // 4. Backoffice Admin: Usuarios y Auditoría (W8 / W13 / U2 / U6)
    if (pathname === "/admin/usuarios" && method === "GET") {
      const role = params.get("role");
      const activeParam = params.get("active");
      const q = (params.get("q") || "").trim().toLowerCase();
      const filtered = data.directoryUsers.filter((u) => {
        if (role && !u.roles.includes(role)) return false;
        if (activeParam !== null && activeParam !== "" && String(u.active) !== activeParam) return false;
        if (q && !u.email.toLowerCase().includes(q) && !u.nationalId.toLowerCase().includes(q)) return false;
        return true;
      });
      return structuredClone(filtered);
    }
    if (pathname === "/admin/usuarios" && method === "POST") {
      const payload = JSON.parse(options.body || "{}");
      const email = String(payload.email || "").trim().toLowerCase();
      const nationalId = String(payload.nationalId || "").trim();
      const roles = Array.isArray(payload.roles) ? payload.roles : [];
      if (!email || !nationalId || !payload.password || payload.password.length < 6 || roles.length === 0) {
        throw new window.CargaApi.ApiError("Completá documento, correo, contraseña (mín. 6 caracteres) y al menos un rol.", 400);
      }
      if (data.directoryUsers.some((u) => u.email.toLowerCase() === email)) {
        throw new window.CargaApi.ApiError("Ya existe un usuario con ese email.", 409, "EMAIL_ALREADY_EXISTS");
      }
      if (data.directoryUsers.some((u) => u.nationalId === nationalId)) {
        throw new window.CargaApi.ApiError("Ya existe un usuario con ese documento.", 409, "NATIONAL_ID_ALREADY_EXISTS");
      }
      const created = {
        id: data.nextId++,
        nationalId,
        email,
        active: true,
        roles,
        companyId: null,
        createdAt: new Date().toISOString()
      };
      data.directoryUsers.push(created);
      data.auditLogs.unshift({
        id: data.nextId++,
        action: "USER_CREATED",
        entityType: "USER",
        entityId: created.id,
        performedBy: "admin@cargauy.uy",
        performedAt: created.createdAt,
        details: `Usuario ${created.email} creado con roles: ${roles.join(", ")}`
      });
      persist(data);
      return structuredClone(created);
    }
    const adminRoleMatch = pathname.match(/^\/admin\/usuarios\/(\d+)\/roles\/([A-Z_]+)$/);
    if (adminRoleMatch && (method === "PUT" || method === "DELETE")) {
      const userId = Number(adminRoleMatch[1]);
      const role = adminRoleMatch[2];
      const target = data.directoryUsers.find((u) => u.id === userId);
      if (!target) {
        throw new window.CargaApi.ApiError("El usuario no existe.", 404);
      }
      if (method === "DELETE" && userId === 2 && role === "ADMINISTRATOR") {
        throw new window.CargaApi.ApiError("Un administrador no puede quitarse su propio rol ADMINISTRATOR.", 409, "SELF_MODIFICATION_NOT_ALLOWED");
      }
      if (method === "PUT" && !target.roles.includes(role)) {
        target.roles.push(role);
        data.auditLogs.unshift({
          id: data.nextId++,
          action: "ROLE_ASSIGNED",
          entityType: "USER",
          entityId: target.id,
          performedBy: "admin@cargauy.uy",
          performedAt: new Date().toISOString(),
          details: `Rol ${role} asignado a ${target.email}`
        });
      } else if (method === "DELETE" && target.roles.includes(role)) {
        target.roles = target.roles.filter((r) => r !== role);
        data.auditLogs.unshift({
          id: data.nextId++,
          action: "ROLE_REMOVED",
          entityType: "USER",
          entityId: target.id,
          performedBy: "admin@cargauy.uy",
          performedAt: new Date().toISOString(),
          details: `Rol ${role} quitado a ${target.email}`
        });
      }
      persist(data);
      return structuredClone(target);
    }
    const adminStatusMatch = pathname.match(/^\/admin\/usuarios\/(\d+)\/estado$/);
    if (adminStatusMatch && method === "PUT") {
      const userId = Number(adminStatusMatch[1]);
      const payload = JSON.parse(options.body || "{}");
      const target = data.directoryUsers.find((u) => u.id === userId);
      if (!target) {
        throw new window.CargaApi.ApiError("El usuario no existe.", 404);
      }
      if (payload.active === false && userId === 2) {
        throw new window.CargaApi.ApiError("Un administrador no puede desactivarse a sí mismo.", 409, "SELF_MODIFICATION_NOT_ALLOWED");
      }
      target.active = Boolean(payload.active);
      data.auditLogs.unshift({
        id: data.nextId++,
        action: target.active ? "USER_ACTIVATED" : "USER_DEACTIVATED",
        entityType: "USER",
        entityId: target.id,
        performedBy: "admin@cargauy.uy",
        performedAt: new Date().toISOString(),
        details: `Cuenta ${target.email} ${target.active ? "activada." : "desactivada."}`
      });
      persist(data);
      return structuredClone(target);
    }
    if (pathname === "/admin/auditoria" && method === "GET") {
      const action = (params.get("action") || "").trim().toUpperCase();
      const entityType = (params.get("entityType") || "").trim().toUpperCase();
      const q = (params.get("q") || "").trim().toLowerCase();
      return structuredClone(data.auditLogs.filter((entry) => {
        if (action && entry.action !== action) return false;
        const userTypes = ["USER", "APP_USER"];
        if (entityType && entry.entityType !== entityType
            && !(userTypes.includes(entityType) && userTypes.includes(entry.entityType))) return false;
        if (q && !entry.performedBy.toLowerCase().includes(q) && !(entry.details || "").toLowerCase().includes(q)) return false;
        return true;
      }));
    }

    // 4b. Backoffice Autoridad: Dashboard y exportación CSV
    if (pathname === "/authority/dashboard" && method === "GET") {
      return {
        enabledCompanies: data.companies.filter((c) => c.active !== false).length,
        enabledVehicles: data.vehicles.length,
        totalDetected: 3,
        totalConfirmed: 1,
        confirmationRate: 1 / 3,
        tripsByMonth: [
          { period: "2026-10", trips: 2 },
          { period: "2026-11", trips: 1 }
        ],
        cargoByIndustry: [
          { industry: "Celulosa", volume: 18 },
          { industry: "Forestal", volume: 22 },
          { industry: "Granos", volume: 28 }
        ],
        infractionsByType: [
          { type: "OVERWEIGHT", detected: 1, confirmed: 1 },
          { type: "EXPIRED_PERMIT", detected: 1, confirmed: 0 },
          { type: "UNDECLARED_TRIP", detected: 1, confirmed: 0 }
        ]
      };
    }
    if (pathname === "/authority/dashboard/export.csv" && method === "GET") {
      const csv = [
        "indicador,periodo,valor,confirmadas",
        '"empresas_habilitadas","","1",""',
        '"vehiculos_habilitados","","3",""',
        '"infracciones_detectadas","","3",""',
        '"infracciones_confirmadas","","1",""',
        '"tasa_confirmacion","","0.3333333333333333",""',
        '"viajes","2026-10","2",""',
        '"viajes","2026-11","1",""',
        '"volumen_por_rubro","Celulosa","18",""',
        '"volumen_por_rubro","Forestal","22",""',
        '"volumen_por_rubro","Granos","28",""',
        '"infracciones_por_tipo","OVERWEIGHT","1","1"',
        '"infracciones_por_tipo","EXPIRED_PERMIT","1","0"',
        '"infracciones_por_tipo","UNDECLARED_TRIP","1","0"'
      ].join("\n") + "\n";
      return typeof Blob === "function" ? new Blob([csv], { type: "text/csv; charset=utf-8" }) : csv;
    }

    // 5. Vehículos de la empresa
    if (pathname === "/empresa/vehiculos" && method === "GET") {
      return structuredClone(data.vehicles);
    }
    const match = pathname.match(/^\/empresa\/vehiculos(?:\/(\d+))?$/);
    if (!match) {
      throw new window.CargaApi.ApiError("Esta operación no está disponible en los datos de prueba.", 404);
    }
    const id = match[1] ? Number(match[1]) : null;
    const index = data.vehicles.findIndex((vehicle) => vehicle.id === id);
    if (id !== null && index === -1) {
      throw new window.CargaApi.ApiError("No se encontró el vehículo.", 404);
    }
    if (method === "DELETE" && id !== null) {
      if (data.trips.some((trip) => trip.vehicle.id === id)) {
        throw new window.CargaApi.ApiError("El vehículo tiene viajes registrados y no se puede dar de baja.", 409);
      }
      data.vehicles.splice(index, 1);
      persist(data);
      return null;
    }
    if ((method === "POST" && id === null) || (method === "PUT" && id !== null)) {
      const payload = JSON.parse(options.body);
      const normalizedPlate = payload.plate.replace(/\s/g, "").toUpperCase();
      if (data.vehicles.some((vehicle) => vehicle.id !== id
          && vehicle.plate.replace(/\s/g, "").toUpperCase() === normalizedPlate)) {
        throw new window.CargaApi.ApiError("Ya existe un vehículo con esa matrícula.", 409);
      }
      const parts = new Intl.DateTimeFormat("en", { timeZone: "America/Montevideo", year: "numeric", month: "2-digit", day: "2-digit" }).formatToParts(new Date());
      const datePart = (type) => parts.find((part) => part.type === type).value;
      const today = `${datePart("year")}-${datePart("month")}-${datePart("day")}`;
      const vehicle = { ...payload, permitStartOn: payload.permitStartOn || (id === null ? today : data.vehicles[index].permitStartOn),
        id: id === null ? data.nextId++ : id };
      if (id === null) {
        data.vehicles.push(vehicle);
      } else {
        data.vehicles[index] = vehicle;
        data.trips.forEach((trip) => {
          if (trip.vehicle.id === id) {
            trip.vehicle.plate = vehicle.plate;
          }
        });
      }
      persist(data);
      return structuredClone(vehicle);
    }
    throw new window.CargaApi.ApiError("Esta operación no está disponible en los datos de prueba.", 405);
  }

  window.CargaDemo = Object.freeze({ start, request });
})();
