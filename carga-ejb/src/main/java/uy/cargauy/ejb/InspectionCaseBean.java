package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import jakarta.inject.Inject;

import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionCaseService;
import uy.cargauy.common.InspectionParameterService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionCaseActionDto;
import uy.cargauy.common.dto.InspectionCaseCreateDto;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.common.dto.InspectionResolutionDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.Company;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.DefenseStatement;
import uy.cargauy.entity.InspectionCase;
import uy.cargauy.entity.InspectionCaseAction;
import uy.cargauy.entity.InspectionCaseStatus;
import uy.cargauy.entity.InspectionResolution;
import uy.cargauy.entity.InspectionParameter;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.TrackingPosition;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.TripRoute;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.Weighing;
import uy.cargauy.ejb.ObservabilityMetricsBean;


@Stateless
public class InspectionCaseBean implements InspectionCaseService {

    public static final String ACTION_CASE_DETECTED = "CASE_DETECTED";
    public static final String ACTION_CASE_CONFIRMED = "CASE_CONFIRMED";
    public static final String ACTION_CASE_DISMISSED = "CASE_DISMISSED";
    public static final String ERROR_CASE_ALREADY_RESOLVED = "CASE_ALREADY_RESOLVED";
    public static final int MAX_REASON_LENGTH = 1000;

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;
	@Inject
	private ObservabilityMetricsBean metricsBean;

    public InspectionCaseBean() {
    }

    InspectionCaseBean(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public InspectionCaseDto createOrGetCase(AuthenticatedUser actor, InspectionCaseCreateDto data) {
        if (actor != null) {
            AccessControl.requireRole(actor, Roles.OFFICIAL, Roles.AUTHORITY);
        }
        if (data == null) {
            throw ServiceException.validation("Faltan los datos del caso de fiscalizacion.");
        }
        if (data.getVehicleId() == null || data.getVehicleId() <= 0) {
            throw ServiceException.validation("El vehiculo es obligatorio para abrir un caso de fiscalizacion.");
        }
        String caseType = requireText(data.getCaseType(), "El tipo de caso", 120).toUpperCase(Locale.ROOT);
        String dedupKey = normalizeDedupKey(caseType, data);

        if (dedupKey != null) {
            InspectionCase existing = findByDedupKey(dedupKey);
            if (existing != null) {
                return toDto(existing, findActions(existing.getId()), findResolutionByCaseId(existing.getId()));
            }
        }

        Vehicle vehicle = entityManager.find(Vehicle.class, data.getVehicleId());
        if (vehicle == null) {
            throw ServiceException.notFound("El vehiculo indicado no existe.");
        }

        Trip trip = null;
        if (data.getTripId() != null) {
            trip = entityManager.find(Trip.class, data.getTripId());
            if (trip == null) {
                throw ServiceException.notFound("El viaje indicado no existe.");
            }
        }

        Weighing weighing = null;
        if (data.getWeighingId() != null) {
            weighing = entityManager.find(Weighing.class, data.getWeighingId());
            if (weighing == null) {
                throw ServiceException.notFound("El pesaje indicado no existe.");
            }
        }

        TrackingPosition trackingPosition = null;
        if (data.getTrackingPositionId() != null) {
            trackingPosition = entityManager.find(TrackingPosition.class, data.getTrackingPositionId());
            if (trackingPosition == null) {
                throw ServiceException.notFound("La posicion de tracking indicada no existe.");
            }
        }

        TripEvent tripEvent = null;
        if (data.getTripEventId() != null) {
            tripEvent = entityManager.find(TripEvent.class, data.getTripEventId());
            if (tripEvent == null) {
                throw ServiceException.notFound("El evento de viaje indicado no existe.");
            }
        }

        AppUser actorUser = null;
        if (actor != null && actor.getId() != null) {
            actorUser = entityManager.find(AppUser.class, actor.getId());
        }

        OffsetDateTime now = OffsetDateTime.now();

        InspectionCase inspectionCase = new InspectionCase();
        inspectionCase.setVehicle(vehicle);
        inspectionCase.setTrip(trip);
        inspectionCase.setCaseType(caseType);
        inspectionCase.setStatus(InspectionCaseStatus.IN_RESPONSE_PERIOD);
        inspectionCase.setDeadlineAt(now.plusDays(defensePeriodDays()));
        inspectionCase.setEvidence(trimOrNull(data.getEvidence()));
        inspectionCase.setOriginatedAt(now);
        inspectionCase.setDedupKey(dedupKey);
        inspectionCase.setWeighing(weighing);
        inspectionCase.setTrackingPosition(trackingPosition);
        if (tripEvent != null) {
            inspectionCase.setTripEvent(tripEvent);
        } else {
            inspectionCase.setTripEventId(data.getTripEventId());
        }

        try {
            entityManager.persist(inspectionCase);
            entityManager.flush();
        } catch (PersistenceException e) {
            if (dedupKey != null && isUniqueViolation(e)) {
                InspectionCase existing = findByDedupKey(dedupKey);
                if (existing != null) {
                    return toDto(existing, findActions(existing.getId()), findResolutionByCaseId(existing.getId()));
                }
            }
            throw e;
        }

        InspectionCaseAction action = new InspectionCaseAction();
        action.setInspectionCase(inspectionCase);
        action.setPerformedByUser(actorUser);
        action.setAction(ACTION_CASE_DETECTED);
        String grounds = trimOrNull(data.getActionGrounds());
        if (grounds == null) {
            grounds = trimOrNull(data.getEvidence());
        }
        action.setGrounds(grounds);
        action.setPerformedAt(now);
        entityManager.persist(action);
        entityManager.flush();
		if (metricsBean != null) {
    		metricsBean.incrementCasosDetectados();
		}
        return toDto(inspectionCase, List.of(toActionDto(action)), null);
    }

    @Override
    public List<InspectionCaseDto> listCases(AuthenticatedUser caller, String status, String caseType, Long vehicleId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.RESPONSIBLE);
        boolean isOfficialOrAuthority = caller.hasRole(Roles.OFFICIAL) || caller.hasRole(Roles.AUTHORITY);
        Long companyFilter = isOfficialOrAuthority ? null : AccessControl.requireCompany(caller);

        InspectionCaseStatus statusEnum = parseStatusFilter(status);
        String normalizedType = trimOrNull(caseType) != null ? caseType.trim().toUpperCase(Locale.ROOT) : null;

        StringBuilder jpql = new StringBuilder(
                "SELECT c FROM InspectionCase c JOIN FETCH c.vehicle WHERE 1=1");
        if (companyFilter != null) {
            jpql.append(" AND c.vehicle.companyId = :companyId");
        }
        if (statusEnum != null) {
            jpql.append(" AND c.status = :status");
        }
        if (normalizedType != null) {
            jpql.append(" AND UPPER(c.caseType) = :caseType");
        }
        if (vehicleId != null) {
            jpql.append(" AND c.vehicle.id = :vehicleId");
        }
        jpql.append(" ORDER BY c.originatedAt DESC, c.id DESC");

        TypedQuery<InspectionCase> query = entityManager.createQuery(jpql.toString(), InspectionCase.class);
        if (companyFilter != null) {
            query.setParameter("companyId", companyFilter);
        }
        if (statusEnum != null) {
            query.setParameter("status", statusEnum);
        }
        if (normalizedType != null) {
            query.setParameter("caseType", normalizedType);
        }
        if (vehicleId != null) {
            query.setParameter("vehicleId", vehicleId);
        }

        return toSummaryDtos(query.getResultList());
    }

    @Override
    public InspectionCaseDto getCase(AuthenticatedUser caller, Long caseId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.RESPONSIBLE);
        if (caseId == null || caseId <= 0) {
            throw ServiceException.validation("El identificador del caso no es valido.");
        }
        boolean isOfficialOrAuthority = caller.hasRole(Roles.OFFICIAL) || caller.hasRole(Roles.AUTHORITY);

        InspectionCase inspectionCase = entityManager.find(InspectionCase.class, caseId);
        if (inspectionCase == null) {
            throw ServiceException.notFound("Caso de fiscalizacion no encontrado.");
        }
        if (!isOfficialOrAuthority) {
            Long companyIdOfCase = inspectionCase.getVehicle() != null ? inspectionCase.getVehicle().getCompanyId() : null;
            AccessControl.requireSameCompany(caller, companyIdOfCase);
        }
        return withDefense(toDetailDto(
                inspectionCase,
                findActions(inspectionCase.getId()),
                findResolutionByCaseId(inspectionCase.getId())), findDefense(caseId));
    }

    @Override
    public List<InspectionCaseDto> listCasesForCompany(AuthenticatedUser caller, Long companyId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY);
        if (companyId == null || companyId <= 0) {
            throw ServiceException.validation("El identificador de la empresa no es valido.");
        }
        List<InspectionCase> cases = entityManager.createQuery(
                        "SELECT c FROM InspectionCase c JOIN FETCH c.vehicle WHERE c.vehicle.companyId = :companyId"
                                + " ORDER BY c.originatedAt DESC, c.id DESC",
                        InspectionCase.class)
                .setParameter("companyId", companyId)
                .getResultList();
        return toSummaryDtos(cases);
    }

    @Override
    public InspectionCaseDto submitDefense(AuthenticatedUser caller, Long caseId, String content) {
        AccessControl.requireRole(caller, Roles.RESPONSIBLE);
        if (caseId == null || caseId <= 0) throw ServiceException.validation("El identificador del caso no es valido.");
        String text = requireText(content, "El descargo", 10000);
        InspectionCase c = entityManager.find(InspectionCase.class, caseId, LockModeType.PESSIMISTIC_WRITE);
        if (c == null) throw ServiceException.notFound("Caso de fiscalizacion no encontrado.");
        AccessControl.requireSameCompany(caller, c.getVehicle().getCompanyId());
        if (isAlreadyResolved(c) || findResolutionByCaseId(caseId) != null)
            throw ServiceException.conflict(ERROR_CASE_ALREADY_RESOLVED, "El caso ya fue resuelto.");
        if (findDefense(caseId) != null)
            throw ServiceException.conflict("DEFENSE_ALREADY_SUBMITTED", "Ya se presento un descargo para este caso.");
        OffsetDateTime now = OffsetDateTime.now();
        if (c.getDeadlineAt() == null || now.isAfter(c.getDeadlineAt()))
            throw ServiceException.conflict("DEFENSE_PERIOD_CLOSED", "El plazo de descargo no esta vigente.");
        AppUser user = entityManager.find(AppUser.class, caller.getId());
        if (user == null) throw ServiceException.notFound("El usuario autenticado no existe.");
        Company company = entityManager.find(Company.class, c.getVehicle().getCompanyId());
        DefenseStatement defense = new DefenseStatement();
        defense.setInspectionCase(c);
        defense.setCompany(company);
        defense.setContent(text);
        defense.setSubmittedAt(now);
        entityManager.persist(defense);
        InspectionCaseAction action = new InspectionCaseAction();
        action.setInspectionCase(c);
        action.setPerformedByUser(user);
        action.setAction("DEFENSE_SUBMITTED");
        action.setGrounds("Descargo presentado por el responsable.");
        action.setPerformedAt(now);
        entityManager.persist(action);
        entityManager.flush();
        return withDefense(toDetailDto(c, findActions(caseId), null), defense);
    }

    private DefenseStatement findDefense(Long caseId) {
        List<DefenseStatement> rows = entityManager.createQuery(
                "SELECT d FROM DefenseStatement d WHERE d.inspectionCase.id = :caseId", DefenseStatement.class)
                .setParameter("caseId", caseId).getResultList();
        return rows.isEmpty() ? null : rows.get(0);
    }

    private InspectionCaseDto withDefense(InspectionCaseDto dto, DefenseStatement defense) {
        if (defense != null) {
            dto.setDefenseContent(defense.getContent());
            dto.setDefenseSubmittedAt(defense.getSubmittedAt());
        }
        return dto;
    }

    @Override
    public InspectionCaseDto confirmCase(AuthenticatedUser caller, Long caseId, String reason) {
        return resolveCase(
                caller,
                caseId,
                reason,
                InspectionCaseStatus.CONFIRMED,
                ACTION_CASE_CONFIRMED,
                "Infraccion confirmada por funcionario.");
    }

    @Override
    public InspectionCaseDto dismissCase(AuthenticatedUser caller, Long caseId, String reason) {
        return resolveCase(
                caller,
                caseId,
                reason,
                InspectionCaseStatus.DISMISSED,
                ACTION_CASE_DISMISSED,
                "Caso desestimado por funcionario.");
    }

    private InspectionCaseDto resolveCase(
            AuthenticatedUser caller,
            Long caseId,
            String reason,
            InspectionCaseStatus targetStatus,
            String actionCode,
            String defaultGrounds) {
        AccessControl.requireRole(caller, Roles.OFFICIAL);
        if (caseId == null || caseId <= 0) {
            throw ServiceException.validation("El identificador del caso no es valido.");
        }
        if (reason != null && reason.trim().length() > MAX_REASON_LENGTH) {
            throw ServiceException.validation("El motivo admite como maximo " + MAX_REASON_LENGTH + " caracteres.");
        }
        String normalizedReason = trimOrNull(reason);

        InspectionCase inspectionCase = entityManager.find(InspectionCase.class, caseId, LockModeType.PESSIMISTIC_WRITE);
        if (inspectionCase == null) {
            throw ServiceException.notFound("Caso de fiscalizacion no encontrado.");
        }

        if (isAlreadyResolved(inspectionCase) || findResolutionByCaseId(caseId) != null) {
            throw ServiceException.conflict(
                    ERROR_CASE_ALREADY_RESOLVED,
                    "El caso de fiscalizacion ya fue resuelto.");
        }

        DefenseStatement defense = findDefense(caseId);
        if (targetStatus == InspectionCaseStatus.CONFIRMED && defense == null
                && inspectionCase.getDeadlineAt() != null && !OffsetDateTime.now().isAfter(inspectionCase.getDeadlineAt())) {
            throw ServiceException.conflict("DEFENSE_PERIOD_OPEN", "No se puede confirmar mientras este abierto el plazo sin descargo.");
        }

        AppUser officialUser = resolveOfficialUser(caller);
        OffsetDateTime now = OffsetDateTime.now();
        String effectiveGrounds = normalizedReason != null ? normalizedReason : defaultGrounds;

        inspectionCase.setStatus(targetStatus);

        InspectionResolution resolution = new InspectionResolution();
        resolution.setInspectionCase(inspectionCase);
        resolution.setResolvedByUser(officialUser);
        resolution.setGrounds(effectiveGrounds);
        resolution.setResolvedAt(now);

        try {
            entityManager.persist(resolution);
            entityManager.flush();
        } catch (PersistenceException e) {
            if (isUniqueViolation(e)) {
                throw ServiceException.conflict(
                        ERROR_CASE_ALREADY_RESOLVED,
                        "El caso de fiscalizacion ya fue resuelto.");
            }
            throw e;
        }

        InspectionCaseAction action = new InspectionCaseAction();
        action.setInspectionCase(inspectionCase);
        action.setPerformedByUser(officialUser);
        action.setAction(actionCode);
        action.setGrounds(effectiveGrounds);
        action.setPerformedAt(now);
        entityManager.persist(action);
        entityManager.flush();

        return withDefense(toDetailDto(inspectionCase, findActions(inspectionCase.getId()), resolution), defense);
    }

    private static boolean isAlreadyResolved(InspectionCase inspectionCase) {
        InspectionCaseStatus current = inspectionCase.getStatus();
        return current == InspectionCaseStatus.CONFIRMED || current == InspectionCaseStatus.DISMISSED;
    }

    private AppUser resolveOfficialUser(AuthenticatedUser caller) {
        if (caller == null || caller.getId() == null) {
            throw ServiceException.notFound("El usuario funcionario autenticado no existe.");
        }
        AppUser existing = entityManager.find(AppUser.class, caller.getId());
        if (existing == null) {
            throw ServiceException.notFound("El usuario funcionario autenticado no existe.");
        }
        return existing;
    }

    private long defensePeriodDays() {
        List<InspectionParameter> params = entityManager.createQuery(
                "SELECT p FROM InspectionParameter p WHERE p.key = :key AND p.validUntil IS NULL ORDER BY p.validFrom DESC, p.id DESC",
                InspectionParameter.class).setParameter("key", InspectionParameterService.PARAM_DEFENSE_PERIOD_DAYS)
                .setMaxResults(1).getResultList();
        if (params.isEmpty()) return InspectionParameterService.DEFAULT_DEFENSE_PERIOD_DAYS.longValueExact();
        return params.get(0).getValue().longValueExact();
    }

    private InspectionCase findByDedupKey(String dedupKey) {
        List<InspectionCase> matches = entityManager.createQuery(
                        "SELECT c FROM InspectionCase c WHERE c.dedupKey = :dedupKey",
                        InspectionCase.class)
                .setParameter("dedupKey", dedupKey)
                .getResultList();
        return matches.isEmpty() ? null : matches.get(0);
    }

    private List<InspectionCaseDto> toSummaryDtos(List<InspectionCase> cases) {
        if (cases.isEmpty()) {
            return List.of();
        }
        List<Long> caseIds = cases.stream().map(InspectionCase::getId).toList();
        Map<Long, InspectionResolution> resolutionsByCaseId = findResolutionsByCaseIds(caseIds);
        return cases.stream()
                .map(c -> toDto(c, List.of(), resolutionsByCaseId.get(c.getId())))
                .toList();
    }

    private Map<Long, InspectionResolution> findResolutionsByCaseIds(List<Long> caseIds) {
        if (caseIds == null || caseIds.isEmpty()) {
            return Map.of();
        }
        List<InspectionResolution> matches = entityManager.createQuery(
                        "SELECT r FROM InspectionResolution r LEFT JOIN FETCH r.resolvedByUser"
                                + " WHERE r.inspectionCase.id IN :caseIds",
                        InspectionResolution.class)
                .setParameter("caseIds", caseIds)
                .getResultList();
        Map<Long, InspectionResolution> byCaseId = new HashMap<>(matches.size());
        for (InspectionResolution resolution : matches) {
            if (resolution.getInspectionCase() != null) {
                byCaseId.putIfAbsent(resolution.getInspectionCase().getId(), resolution);
            }
        }
        return byCaseId;
    }

    private InspectionResolution findResolutionByCaseId(Long caseId) {
        if (caseId == null) {
            return null;
        }
        List<InspectionResolution> matches = entityManager.createQuery(
                        "SELECT r FROM InspectionResolution r WHERE r.inspectionCase.id = :caseId",
                        InspectionResolution.class)
                .setParameter("caseId", caseId)
                .getResultList();
        return matches.isEmpty() ? null : matches.get(0);
    }

    private List<InspectionCaseActionDto> findActions(Long caseId) {
        if (caseId == null) {
            return List.of();
        }
        return entityManager.createQuery(
                        "SELECT a FROM InspectionCaseAction a WHERE a.inspectionCase.id = :caseId ORDER BY a.performedAt ASC, a.id ASC",
                        InspectionCaseAction.class)
                .setParameter("caseId", caseId)
                .getResultList()
                .stream()
                .map(this::toActionDto)
                .toList();
    }

    private InspectionCaseDto toDto(
            InspectionCase c,
            List<InspectionCaseActionDto> actions,
            InspectionResolution resolution) {
        InspectionCaseDto dto = new InspectionCaseDto();
        dto.setId(c.getId());
        if (c.getVehicle() != null) {
            Vehicle v = c.getVehicle();
            dto.setVehicleId(v.getId());
            dto.setLicensePlate(v.getLicensePlate());
            dto.setCompanyId(v.getCompanyId());
            Company company = resolveCompany(v);
            if (company != null) {
                dto.setCompanyName(company.getTradeName() != null ? company.getTradeName() : company.getLegalName());
            }
        }
        if (c.getTrip() != null) {
            dto.setTripId(c.getTrip().getId());
        }
        dto.setCaseType(c.getCaseType());
        dto.setStatus(c.getStatus() != null ? c.getStatus().name() : null);
        dto.setEvidence(c.getEvidence());
        dto.setDedupKey(c.getDedupKey());
        if (c.getWeighing() != null) {
            dto.setWeighingId(c.getWeighing().getId());
        }
        if (c.getTrackingPosition() != null) {
            dto.setTrackingPositionId(c.getTrackingPosition().getId());
        }
        dto.setTripEventId(c.getTripEventId());
        dto.setOriginatedAt(c.getOriginatedAt());
        dto.setDeadlineAt(c.getDeadlineAt());
        if (resolution != null) {
            dto.setResolution(toResolutionDto(resolution, c.getStatus()));
        }
        dto.setActions(actions);
        return dto;
    }

    private InspectionCaseDto.TrackingEvidence toTrackingEvidence(TrackingPosition tp) {
        InspectionCaseDto.TrackingEvidence te = new InspectionCaseDto.TrackingEvidence();
        te.setId(tp.getId());
        if (tp.getPeripheralNode() != null) {
            te.setPeripheralNodeId(tp.getPeripheralNode().getId());
            te.setNodeName(tp.getPeripheralNode().getName());
        }
        te.setLatitude(tp.getLatitude());
        te.setLongitude(tp.getLongitude());
        te.setRecordedAt(tp.getRecordedAt());
        return te;
    }

    private InspectionCaseDto toDetailDto(
            InspectionCase c,
            List<InspectionCaseActionDto> actions,
            InspectionResolution resolution) {
        InspectionCaseDto dto = toDto(c, actions, resolution);

        if (c.getVehicle() != null) {
            Vehicle v = c.getVehicle();
            InspectionCaseDto.VehicleDetail vd = new InspectionCaseDto.VehicleDetail();
            vd.setId(v.getId());
            vd.setCompanyId(v.getCompanyId());
            vd.setLicensePlate(v.getLicensePlate());
            vd.setBrand(v.getBrand());
            vd.setModel(v.getModel());
            vd.setWeight(v.getWeight());
            vd.setLoadCapacity(v.getLoadCapacity());
            vd.setPermitNumber(v.getPermitNumber());
            vd.setPermitStartAt(v.getPermitStartAt());
            vd.setPermitExpirationAt(v.getPermitExpirationAt());
            vd.setItvExpirationAt(v.getItvExpirationAt());
            dto.setVehicle(vd);

            Company comp = resolveCompany(v);
            if (comp != null) {
                InspectionCaseDto.CompanyDetail cd = new InspectionCaseDto.CompanyDetail();
                cd.setId(comp.getId());
                cd.setRegistrationNumber(comp.getRegistrationNumber());
                cd.setLegalName(comp.getLegalName());
                cd.setTradeName(comp.getTradeName());
                cd.setAddress(comp.getAddress());
                cd.setActive(comp.isActive());
                dto.setCompany(cd);
            }
        }

        if (c.getTrip() != null) {
            Trip t = c.getTrip();
            InspectionCaseDto.TripDetail td = new InspectionCaseDto.TripDetail();
            td.setId(t.getId());
            td.setStatus(t.getStatus());
            td.setDriverUserId(t.getDriverUserId());
            Guide g = t.getGuide();
            if (g != null) {
                td.setGuideId(g.getId());
                td.setOrigin(g.getOrigin());
                td.setDestination(g.getDestination());
                td.setClientIndustry(g.getClientIndustry());
                td.setCargoVolume(g.getCargoVolume());
                td.setGuideAt(g.getGuideAt());
                td.setOriginLat(g.getOriginLat());
                td.setOriginLon(g.getOriginLon());
                td.setDestinationLat(g.getDestinationLat());
                td.setDestinationLon(g.getDestinationLon());
            }
            if (t.getId() != null) {
                try {
                    List<TripRoute> routes = entityManager.createQuery(
                                    "SELECT r FROM TripRoute r WHERE r.trip.id = :tripId",
                                    TripRoute.class)
                            .setParameter("tripId", t.getId())
                            .getResultList();
                    if (!routes.isEmpty()) {
                        td.setRoutePolyline(routes.get(0).getPolyline());
                    }
                    List<TrackingPosition> history = entityManager.createQuery(
                                    "SELECT p FROM TrackingPosition p WHERE p.trip.id = :tripId ORDER BY p.recordedAt ASC, p.id ASC",
                                    TrackingPosition.class)
                            .setParameter("tripId", t.getId())
                            .getResultList();
                    td.setPositionsHistory(history.stream().map(this::toTrackingEvidence).toList());
                } catch (Exception ignored) {
                }
            }
            dto.setTrip(td);
        }

        if (c.getWeighing() != null) {
            Weighing w = c.getWeighing();
            InspectionCaseDto.WeighingEvidence we = new InspectionCaseDto.WeighingEvidence();
            we.setId(w.getId());
            we.setPeripheralNodeId(w.getPeripheralNodeId());
            PeripheralNode node = w.getPeripheralNode();
            if (node != null) {
                we.setNodeName(node.getName());
                if (we.getPeripheralNodeId() == null) {
                    we.setPeripheralNodeId(node.getId());
                }
            }
            we.setLicensePlate(w.getLicensePlate());
            we.setTollName(w.getTollName());
            we.setRecordedWeight(w.getRecordedWeight());
            we.setRecordedAt(w.getRecordedAt());
            dto.setWeighing(we);
        }

        if (c.getTrackingPosition() != null) {
            dto.setTrackingPosition(toTrackingEvidence(c.getTrackingPosition()));
        }

        TripEvent ev = c.getTripEvent();
        if (ev == null && c.getTripEventId() != null) {
            ev = entityManager.find(TripEvent.class, c.getTripEventId());
        }
        if (ev != null) {
            InspectionCaseDto.TripEventEvidence ee = new InspectionCaseDto.TripEventEvidence();
            ee.setId(ev.getId());
            ee.setEventType(ev.getEventType());
            ee.setEventAt(ev.getEventAt());
            ee.setEventVolume(ev.getEventVolume());
            ee.setIncidentDescription(ev.getIncidentDescription());
            ee.setPhotoUrl(ev.getPhotoUrl());
            dto.setTripEvent(ee);
        }

        return dto;
    }

    private Company resolveCompany(Vehicle v) {
        if (v == null) {
            return null;
        }
        if (v.getCompany() != null) {
            return v.getCompany();
        }
        if (v.getCompanyId() != null) {
            return entityManager.find(Company.class, v.getCompanyId());
        }
        return null;
    }

    private InspectionResolutionDto toResolutionDto(InspectionResolution r, InspectionCaseStatus caseStatus) {
        InspectionResolutionDto dto = new InspectionResolutionDto();
        dto.setId(r.getId());
        if (r.getInspectionCase() != null) {
            dto.setInspectionCaseId(r.getInspectionCase().getId());
        }
        dto.setStatus(caseStatus != null ? caseStatus.name() : null);
        if (r.getResolvedByUser() != null) {
            AppUser u = r.getResolvedByUser();
            dto.setResolvedByUserId(u.getId());
            dto.setResolvedByEmail(u.getEmail());
            dto.setResolvedByNationalId(u.getNationalId());
            dto.setResolvedByName(u.getEmail() != null ? u.getEmail() : u.getNationalId());
        }
        dto.setReason(r.getGrounds());
        dto.setGrounds(r.getGrounds());
        dto.setResolvedAt(r.getResolvedAt());
        return dto;
    }

    private InspectionCaseActionDto toActionDto(InspectionCaseAction a) {
        InspectionCaseActionDto dto = new InspectionCaseActionDto();
        dto.setId(a.getId());
        if (a.getInspectionCase() != null) {
            dto.setInspectionCaseId(a.getInspectionCase().getId());
        }
        if (a.getPerformedByUser() != null) {
            dto.setPerformedByUserId(a.getPerformedByUser().getId());
            dto.setPerformedByEmail(a.getPerformedByUser().getEmail());
        }
        dto.setAction(a.getAction());
        dto.setGrounds(a.getGrounds());
        dto.setPerformedAt(a.getPerformedAt());
        return dto;
    }

    private static String normalizeDedupKey(String caseType, InspectionCaseCreateDto data) {
        String explicit = trimOrNull(data.getDedupKey());
        if (explicit != null) {
            if (explicit.length() > 160) {
                throw ServiceException.validation("La clave de deduplicacion admite como maximo 160 caracteres.");
            }
            return explicit;
        }
        if (data.getWeighingId() != null) {
            return caseType + ":WEIGHING:" + data.getWeighingId();
        }
        if (data.getTrackingPositionId() != null) {
            return caseType + ":TRACKING:" + data.getTrackingPositionId();
        }
        if (data.getTripEventId() != null) {
            return caseType + ":TRIP_EVENT:" + data.getTripEventId();
        }
        return null;
    }

    private static InspectionCaseStatus parseStatusFilter(String status) {
        String trimmed = trimOrNull(status);
        if (trimmed == null) {
            return null;
        }
        try {
            return InspectionCaseStatus.valueOf(trimmed.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ServiceException(
                    ServiceException.Type.VALIDATION,
                    "INVALID_STATUS",
                    "Estado de caso de fiscalizacion invalido: " + trimmed);
        }
    }

    private static String requireText(String value, String label, int maxLength) {
        String trimmed = trimOrNull(value);
        if (trimmed == null) {
            throw ServiceException.validation(label + " es obligatorio.");
        }
        if (trimmed.length() > maxLength) {
            throw ServiceException.validation(label + " admite como maximo " + maxLength + " caracteres.");
        }
        return trimmed;
    }

    private static String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isUniqueViolation(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
