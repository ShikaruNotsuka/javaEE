package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.CompanyApplicationCreateDto;
import uy.cargauy.common.dto.CompanyApplicationDto;
import uy.cargauy.common.dto.CompanyApplicationReviewDto;
import uy.cargauy.common.dto.CompanyCreateDto;
import uy.cargauy.common.dto.CompanyUpdateDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.entity.Company;
import uy.cargauy.entity.CompanyApplication;
import uy.cargauy.entity.CompanyMembership;

/**
 * U4 / CU-11 y CU-12 (solicitudes de empresa), CU-20 (gestión de empresas del funcionario),
 * U5 (choferes de la empresa) y U6 (auditoría).
 *
 * El usuario llega del token ya validado contra la base (U3). Los roles se guardan en
 * app_user_role y la empresa en company_membership (una por usuario).
 */
@Stateless
public class CompanyBean {

    // En la API el estado aprobado se llama APPROVED; en la base es ACCEPTED.
    static final String PENDING = "PENDING";
    static final String APPROVED = "APPROVED";
    static final String REJECTED = "REJECTED";
    private static final String DB_ACCEPTED = "ACCEPTED";

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    // ==========================================
    // U4: Solicitudes de empresa
    // ==========================================

    public CompanyApplicationDto createApplication(AuthenticatedUser user, CompanyApplicationCreateDto dto) {
        if (user == null) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        // CU-11 6.A: datos obligatorios. El nombre comercial es opcional (si falta, la razón social).
        CompanyApplicationCreateDto data = dto == null ? new CompanyApplicationCreateDto() : dto;
        String rut = required(data.getRut(), "el RUT");
        String legalName = required(data.getLegalName(), "la razón social");
        String address = required(data.getAddress(), "la dirección");
        String commercialName = data.getCommercialName() == null || data.getCommercialName().isBlank()
                ? legalName : data.getCommercialName().trim();

        if (findCompanyOf(user.getId()) != null) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "ALREADY_IN_COMPANY",
                    "Ya pertenecés a una empresa.");
        }

        Long pendingCount = entityManager.createQuery(
                "SELECT COUNT(a) FROM CompanyApplication a WHERE a.applicantUser.id = :userId AND a.status = :status", Long.class)
                .setParameter("userId", user.getId())
                .setParameter("status", PENDING)
                .getSingleResult();
        if (pendingCount > 0) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "PENDING_APPLICATION_EXISTS",
                    "Ya posee una solicitud de empresa pendiente.");
        }

        Long existingRut = entityManager.createQuery(
                "SELECT COUNT(a) FROM CompanyApplication a WHERE a.rut = :rut AND a.status <> :rejected", Long.class)
                .setParameter("rut", rut)
                .setParameter("rejected", REJECTED)
                .getSingleResult();
        // CU-11 6.B: también contra las empresas ya creadas (datos de prueba o alta directa de CU-20),
        // para que la aprobación no choque con el RUT único de company.
        if (existingRut > 0 || companyWithRutExists(rut)) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "ACTIVE_RUT_EXISTS",
                    "Ya existe una solicitud activa con el RUT indicado.");
        }

        CompanyApplication app = new CompanyApplication();
        app.setRut(rut);
        app.setLegalName(legalName);
        app.setCommercialName(commercialName);
        app.setAddress(address);
        app.setStatus(PENDING);
        app.setApplicantUser(entityManager.find(AppUser.class, user.getId()));
        app.setCreatedAt(LocalDateTime.now());

        entityManager.persist(app);
        entityManager.flush();

        AuditLog audit = new AuditLog(
                "CREATE_COMPANY_APPLICATION",
                "COMPANY_APPLICATION",
                app.getId(),
                user.getEmail(),
                "Solicitud de empresa enviada para RUT " + app.getRut() + " (" + app.getLegalName() + ")"
        );
        entityManager.persist(audit);

        return mapToDto(app);
    }

    public List<CompanyApplicationDto> listMyApplications(AuthenticatedUser user) {
        if (user == null) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        return entityManager.createQuery(
                        "SELECT a FROM CompanyApplication a WHERE a.applicantUser.id = :userId ORDER BY a.createdAt DESC, a.id DESC",
                        CompanyApplication.class)
                .setParameter("userId", user.getId())
                .getResultList()
                .stream()
                .map(this::mapToDto)
                .toList();
    }

    public List<CompanyApplicationDto> listApplications(AuthenticatedUser official, String status) {
        AccessControl.requireRole(official, Roles.OFFICIAL);

        String dbStatus = status == null || status.isBlank() ? null : toDbStatus(status);
        String queryStr = "SELECT a FROM CompanyApplication a"
                + (dbStatus != null ? " WHERE a.status = :status" : "")
                + " ORDER BY a.createdAt DESC";

        var query = entityManager.createQuery(queryStr, CompanyApplication.class);
        if (dbStatus != null) {
            query.setParameter("status", dbStatus);
        }
        return query.getResultList().stream().map(this::mapToDto).toList();
    }

    // ==========================================
    // CU-20: Gestionar empresas de transporte
    // ==========================================

    /** CU-20 paso 2: todas las empresas, activas y dadas de baja, con su responsable. */
    public List<Map<String, Object>> listCompanies(AuthenticatedUser official) {
        AccessControl.requireRole(official, Roles.OFFICIAL);

        List<Company> companies = entityManager.createQuery(
                        "SELECT c FROM Company c ORDER BY c.createdAt DESC, c.id DESC",
                        Company.class)
                .getResultList();
        Map<Long, Object[]> responsibles = new HashMap<>();
        for (Object row : entityManager.createNativeQuery("""
                        select m.company_id, u.email, u.national_id
                        from company_membership m
                        join app_user u on u.id = m.user_id
                        join app_user_role ur on ur.user_id = u.id
                        join app_role r on r.id = ur.role_id
                        where cast(r.role as text) = ?1
                        """)
                .setParameter(1, Roles.RESPONSIBLE)
                .getResultList()) {
            Object[] cols = (Object[]) row;
            responsibles.put(((Number) cols[0]).longValue(), cols);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Company c : companies) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", c.getId());
            item.put("applicationId", c.getApplicationId());
            item.put("rut", c.getRegistrationNumber());
            item.put("registrationNumber", c.getRegistrationNumber());
            item.put("legalName", c.getLegalName());
            item.put("commercialName", c.getTradeName());
            item.put("tradeName", c.getTradeName());
            item.put("address", c.getAddress());
            item.put("active", c.isActive());
            item.put("createdAt", c.getCreatedAt());
            Object[] responsible = responsibles.get(c.getId());
            item.put("responsibleEmail", responsible == null ? null : responsible[1]);
            item.put("responsibleNationalId", responsible == null ? null : responsible[2]);
            result.add(item);
        }
        return result;
    }

    /** CU-20 2.A: alta directa. La empresa nace activa y con su responsable. */
    public Long createCompany(AuthenticatedUser official, CompanyCreateDto dto) {
        AccessControl.requireRole(official, Roles.OFFICIAL);
        CompanyCreateDto data = dto == null ? new CompanyCreateDto() : dto;

        // 2.A.5.a: datos obligatorios
        String rut = required(data.getRut(), "el RUT");
        String legalName = required(data.getLegalName(), "la razón social");
        String address = required(data.getAddress(), "la dirección");
        String nationalId = required(data.getResponsibleNationalId(), "la cédula del responsable");
        String commercialName = data.getCommercialName() == null || data.getCommercialName().isBlank()
                ? legalName : data.getCommercialName().trim();

        // 2.A.5.b: el RUT no puede estar en otra empresa ni en una solicitud pendiente o aprobada
        Long activeApplications = entityManager.createQuery(
                "SELECT COUNT(a) FROM CompanyApplication a WHERE a.rut = :rut AND a.status <> :rejected", Long.class)
                .setParameter("rut", rut)
                .setParameter("rejected", REJECTED)
                .getSingleResult();
        if (activeApplications > 0 || companyWithRutExists(rut)) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "ACTIVE_RUT_EXISTS",
                    "Ya existe una empresa con el RUT indicado.");
        }

        // 2.A.5.c: el responsable es un usuario registrado sin empresa
        AppUser responsible = entityManager.createQuery("SELECT u FROM AppUser u WHERE u.nationalId = :nationalId", AppUser.class)
                .setParameter("nationalId", nationalId)
                .getResultStream().findFirst().orElse(null);
        if (responsible == null) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "RESPONSIBLE_NOT_FOUND",
                    "No hay un usuario registrado con la cédula indicada.");
        }
        if (findCompanyOf(responsible.getId()) != null) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "ALREADY_IN_COMPANY",
                    "El usuario indicado ya pertenece a una empresa.");
        }

        // 2.A.6
        Company company = new Company();
        company.setTradeName(commercialName);
        company.setLegalName(legalName);
        company.setRegistrationNumber(rut);
        company.setAddress(address);
        company.setActive(true);
        entityManager.persist(company);

        CompanyMembership membership = new CompanyMembership();
        membership.setCompany(company);
        membership.setUser(responsible);
        entityManager.persist(membership);
        grantRole(responsible.getId(), Roles.RESPONSIBLE);

        entityManager.persist(new AuditLog(
                "CREATE_COMPANY",
                "COMPANY",
                company.getId(),
                official.getEmail(),
                "Alta directa de la empresa " + legalName + " (RUT " + rut + ") con responsable " + responsible.getEmail()));
        return company.getId();
    }

    /** CU-20 2.B: modificar razón social, nombre comercial y dirección. El RUT no cambia. */
    public void updateCompany(AuthenticatedUser official, Long companyId, CompanyUpdateDto dto) {
        AccessControl.requireRole(official, Roles.OFFICIAL);
        CompanyUpdateDto data = dto == null ? new CompanyUpdateDto() : dto;

        // 2.B.4.a
        String legalName = required(data.getLegalName(), "la razón social");
        String address = required(data.getAddress(), "la dirección");
        String commercialName = data.getCommercialName() == null || data.getCommercialName().isBlank()
                ? legalName : data.getCommercialName().trim();
        Company company = findCompany(companyId);

        String before = company.getLegalName() + " / " + company.getTradeName() + " / " + company.getAddress();
        company.setLegalName(legalName);
        company.setTradeName(commercialName);
        company.setAddress(address);

        entityManager.persist(new AuditLog(
                "UPDATE_COMPANY",
                "COMPANY",
                company.getId(),
                official.getEmail(),
                "Empresa RUT " + company.getRegistrationNumber() + " modificada. Antes: " + before
                        + ". Ahora: " + legalName + " / " + commercialName + " / " + address));
    }

    /** CU-20 2.C: baja lógica. La empresa queda inactiva y conserva todo su historial. */
    public void deactivateCompany(AuthenticatedUser official, Long companyId, String reason) {
        AccessControl.requireRole(official, Roles.OFFICIAL);
        String cleanReason = required(reason, "el motivo de la baja");
        Company company = findCompany(companyId);

        // 2.C.3.b
        if (!company.isActive()) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "COMPANY_ALREADY_INACTIVE",
                    "La empresa ya está dada de baja.");
        }
        // 2.C.3.a: un viaje sin terminar es uno sin evento TRIP_END (mismo criterio que TripStatus).
        Number unfinishedTrips = (Number) entityManager.createNativeQuery("""
                        select count(*)
                        from trip t
                        join vehicle v on v.id = t.vehicle_id
                        where v.company_id = ?1
                          and not exists (select 1 from trip_event e
                                          where e.trip_id = t.id and cast(e.event_type as text) = ?2)
                        """)
                .setParameter(1, companyId)
                .setParameter(2, TripStatus.EVENT_TRIP_END)
                .getSingleResult();
        if (unfinishedTrips.longValue() > 0) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "COMPANY_HAS_ACTIVE_TRIPS",
                    "No se puede dar de baja la empresa porque tiene viajes sin terminar.");
        }

        // 2.C.4 y 2.C.5
        company.setActive(false);
        entityManager.persist(new AuditLog(
                "DEACTIVATE_COMPANY",
                "COMPANY",
                company.getId(),
                official.getEmail(),
                "Baja de la empresa " + company.getLegalName() + " (RUT " + company.getRegistrationNumber()
                        + "). Motivo: " + cleanReason));
    }

    /** Para CU-20 2.D: verifica que la empresa exista antes de consultar su fiscalización. */
    public void requireCompanyExists(AuthenticatedUser official, Long companyId) {
        AccessControl.requireRole(official, Roles.OFFICIAL);
        findCompany(companyId);
    }

    private Company findCompany(Long companyId) {
        Company company = companyId == null ? null : entityManager.find(Company.class, companyId);
        if (company == null) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "COMPANY_NOT_FOUND", "La empresa no existe.");
        }
        return company;
    }

    public CompanyApplicationDto reviewApplication(AuthenticatedUser officialUser, Long applicationId,
            CompanyApplicationReviewDto reviewDto) {
        AccessControl.requireRole(officialUser, Roles.OFFICIAL);

        CompanyApplication app = entityManager.find(CompanyApplication.class, applicationId);
        if (app == null) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "APPLICATION_NOT_FOUND", "Solicitud no encontrada.");
        }
        if (!PENDING.equals(app.getStatus())) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "APPLICATION_ALREADY_PROCESSED",
                    "La solicitud ya fue procesada previamente.");
        }

        String decision = reviewDto == null || reviewDto.getStatus() == null ? "" : toDbStatus(reviewDto.getStatus());
        if (!DB_ACCEPTED.equals(decision) && !REJECTED.equals(decision)) {
            throw new ServiceException(ServiceException.Type.VALIDATION, "INVALID_STATUS",
                    "El estado de la revisión debe ser APPROVED o REJECTED.");
        }
        if (REJECTED.equals(decision)
                && (reviewDto.getRejectionReason() == null || reviewDto.getRejectionReason().isBlank())) {
            throw new ServiceException(ServiceException.Type.VALIDATION, "REASON_REQUIRED",
                    "El motivo de rechazo es obligatorio.");
        }

        // Estado y resolved_at van juntos (ck_company_application_resolution): al guardar la
        // empresa Hibernate ya escribe la solicitud. Si algo falla después, se hace rollback.
        app.setStatus(decision);
        app.setResolvedByUser(entityManager.find(AppUser.class, officialUser.getId()));
        app.setResolvedAt(LocalDateTime.now());
        String action;

        if (DB_ACCEPTED.equals(decision)) {
            AppUser applicant = app.getApplicantUser();
            if (findCompanyOf(applicant.getId()) != null) {
                throw new ServiceException(ServiceException.Type.CONFLICT, "ALREADY_IN_COMPANY",
                        "El solicitante ya pertenece a una empresa.");
            }

            if (companyWithRutExists(app.getRut())) {
                throw new ServiceException(ServiceException.Type.CONFLICT, "ACTIVE_RUT_EXISTS",
                        "Ya existe una empresa con el RUT de la solicitud.");
            }

            action = "APPROVE_COMPANY_APPLICATION";

            Company company = new Company();
            company.setApplicationId(app.getId());
            company.setTradeName(app.getCommercialName());
            company.setLegalName(app.getLegalName());
            company.setRegistrationNumber(app.getRut());
            company.setAddress(app.getAddress());
            company.setActive(true);
            entityManager.persist(company);

            CompanyMembership membership = new CompanyMembership();
            membership.setCompany(company);
            membership.setUser(applicant);
            entityManager.persist(membership);

            grantRole(applicant.getId(), Roles.RESPONSIBLE);

        } else {
            app.setRejectionReason(reviewDto.getRejectionReason().trim());
            action = "REJECT_COMPANY_APPLICATION";
        }

        entityManager.persist(new AuditLog(
                action,
                "COMPANY_APPLICATION",
                app.getId(),
                officialUser.getEmail(),
                "Solicitud para RUT " + app.getRut() + " resuelta como " + toApiStatus(app.getStatus())
                        + (app.getRejectionReason() != null ? ". Motivo: " + app.getRejectionReason() : "")));

        return mapToDto(app);
    }

    // ==========================================
    // U5 & U6: Choferes de la empresa y auditoría
    // ==========================================

    public void linkDriverToCompany(AuthenticatedUser responsible, String driverNationalId) {
        AccessControl.requireRole(responsible, Roles.RESPONSIBLE);
        Long companyId = AccessControl.requireCompany(responsible);
        String nationalId = required(driverNationalId, "la cédula del chofer");
        Company company = entityManager.find(Company.class, companyId);

        AppUser driver = entityManager.createQuery("SELECT u FROM AppUser u WHERE u.nationalId = :nationalId", AppUser.class)
                .setParameter("nationalId", nationalId)
                .getResultStream().findFirst().orElse(null);
        if (driver == null) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "DRIVER_NOT_FOUND",
                    "No hay un usuario registrado con esa cédula.");
        }
        if (findCompanyOf(driver.getId()) != null) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "DRIVER_ALREADY_ASSIGNED",
                    "El usuario ya pertenece a una empresa.");
        }

        CompanyMembership membership = new CompanyMembership();
        membership.setCompany(company);
        membership.setUser(driver);
        entityManager.persist(membership);
        grantRole(driver.getId(), Roles.DRIVER);

        entityManager.persist(new AuditLog(
                "LINK_DRIVER",
                "COMPANY",
                company.getId(),
                responsible.getEmail(),
                "Chofer " + driver.getEmail() + " (id " + driver.getId() + ") vinculado a la empresa " + company.getLegalName()));
    }

    public void unlinkDriverFromCompany(AuthenticatedUser responsible, Long driverId) {
        AccessControl.requireRole(responsible, Roles.RESPONSIBLE);
        Long companyId = AccessControl.requireCompany(responsible);

        if (responsible.getId().equals(driverId)) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "SELF_UNLINK_NOT_ALLOWED",
                    "El responsable no puede desvincularse a sí mismo de la empresa.");
        }

        CompanyMembership membership = entityManager.createQuery(
                "SELECT m FROM CompanyMembership m WHERE m.user.id = :driverId AND m.company.id = :companyId", CompanyMembership.class)
                .setParameter("driverId", driverId)
                .setParameter("companyId", companyId)
                .getResultStream().findFirst().orElse(null);
        if (membership == null || !hasRole(driverId, Roles.DRIVER)) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "DRIVER_NOT_LINKED",
                    "El chofer no está vinculado a su empresa.");
        }

        // Un viaje sin terminar es uno sin evento TRIP_END (mismo criterio que TripStatus).
        Number unfinishedTrips = (Number) entityManager.createNativeQuery("""
                        select count(*)
                        from trip t
                        where t.driver_user_id = ?1
                          and not exists (select 1 from trip_event e
                                          where e.trip_id = t.id and cast(e.event_type as text) = ?2)
                        """)
                .setParameter(1, driverId)
                .setParameter(2, TripStatus.EVENT_TRIP_END)
                .getSingleResult();
        if (unfinishedTrips.longValue() > 0) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "DRIVER_HAS_ACTIVE_TRIPS",
                    "No se puede desvincular al chofer porque tiene viajes sin terminar.");
        }

        Company company = membership.getCompany();
        entityManager.remove(membership);
        // Un usuario pertenece a una sola empresa: sin ella deja de ser chofer.
        revokeRole(driverId, Roles.DRIVER);

        entityManager.persist(new AuditLog(
                "UNLINK_DRIVER",
                "COMPANY",
                companyId,
                responsible.getEmail(),
                "Chofer ID " + driverId + " desvinculado de la empresa " + company.getLegalName()));
    }

    // ==========================================
    // Helpers
    // ==========================================

    private CompanyApplicationDto mapToDto(CompanyApplication app) {
        CompanyApplicationDto dto = new CompanyApplicationDto();
        dto.setId(app.getId());
        dto.setRut(app.getRut());
        dto.setLegalName(app.getLegalName());
        dto.setCommercialName(app.getCommercialName());
        dto.setAddress(app.getAddress());
        dto.setStatus(toApiStatus(app.getStatus()));
        AppUser applicant = app.getApplicantUser();
        dto.setApplicantUserId(applicant.getId());
        dto.setApplicantEmail(applicant.getEmail());
        dto.setApplicantNationalId(applicant.getNationalId());
        dto.setCreatedAt(toOffset(app.getCreatedAt()));
        dto.setRejectionReason(app.getRejectionReason());
        dto.setResolvedAt(toOffset(app.getResolvedAt()));
        return dto;
    }

    private static OffsetDateTime toOffset(LocalDateTime dateTime) {
        return dateTime == null ? null : dateTime.atZone(ZoneId.systemDefault()).toOffsetDateTime();
    }

    /** Estado de la API (PENDING, APPROVED, REJECTED) al de la base. */
    private static String toDbStatus(String apiStatus) {
        String status = apiStatus.trim().toUpperCase(Locale.ROOT);
        return switch (status) {
            case PENDING, REJECTED -> status;
            case APPROVED, DB_ACCEPTED -> DB_ACCEPTED;
            default -> throw new ServiceException(ServiceException.Type.VALIDATION, "INVALID_STATUS",
                    "Estado inválido: " + apiStatus + ". Valores: PENDING, APPROVED o REJECTED.");
        };
    }

    private static String toApiStatus(String dbStatus) {
        return DB_ACCEPTED.equals(dbStatus) ? APPROVED : dbStatus;
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) {
            throw ServiceException.validation("Falta " + label + ".");
        }
        return value.trim();
    }

    private boolean companyWithRutExists(String rut) {
        return entityManager.createQuery(
                        "SELECT COUNT(c) FROM Company c WHERE c.registrationNumber = :rut", Long.class)
                .setParameter("rut", rut)
                .getSingleResult() > 0;
    }

    private Long findCompanyOf(Long userId) {
        List<?> rows = entityManager.createNativeQuery(
                        "select m.company_id from company_membership m where m.user_id = ?1")
                .setParameter(1, userId)
                .getResultList();
        return rows.isEmpty() ? null : ((Number) rows.get(0)).longValue();
    }

    private boolean hasRole(Long userId, String role) {
        Number count = (Number) entityManager.createNativeQuery("""
                        select count(*)
                        from app_user_role ur
                        join app_role r on r.id = ur.role_id
                        where ur.user_id = ?1 and cast(r.role as text) = ?2
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .getSingleResult();
        return count.longValue() > 0;
    }

    private void grantRole(Long userId, String role) {
        entityManager.createNativeQuery("""
                        insert into app_user_role (user_id, role_id)
                        select ?1, r.id from app_role r where cast(r.role as text) = ?2
                        on conflict (user_id, role_id) do nothing
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .executeUpdate();
    }

    private void revokeRole(Long userId, String role) {
        entityManager.createNativeQuery("""
                        delete from app_user_role ur
                        using app_role r
                        where ur.role_id = r.id and ur.user_id = ?1 and cast(r.role as text) = ?2
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .executeUpdate();
    }
}
