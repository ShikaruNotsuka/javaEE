package uy.cargauy.ejb;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AdminUserService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.AdminUserCreateDto;
import uy.cargauy.common.dto.AdminUserDto;
import uy.cargauy.common.dto.AuditLogDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.security.PasswordService;

@Stateless
public class AdminUserBean implements AdminUserService {

    private static final Set<String> ALL_ROLES = Set.of(
            Roles.AUTHORITY, Roles.ADMINISTRATOR, Roles.OFFICIAL, Roles.RESPONSIBLE, Roles.DRIVER);
    private static final Set<String> ADMIN_ASSIGNABLE_ROLES = Set.of(
            Roles.ADMINISTRATOR, Roles.AUTHORITY, Roles.OFFICIAL);
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final String AUDIT_ENTITY = "APP_USER";

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Inject
    private PasswordService passwordService;
    
    public List<AdminUserDto> list(AuthenticatedUser admin, String role, Boolean active, String query){
    	requireAdmin(admin);
    	String roleFilter = role == null || role.isBlank() ? null : parseRole(role);
        String text = query == null || query.isBlank()? null : "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
                
        StringBuilder jpql = new StringBuilder("select u from AppUser u where 1 = 1");
        if (active != null) {
            jpql.append(" and u.active = :active");
        }
        if (text != null) {
            jpql.append(" and (lower(u.email) like :text or u.nationalId like :text)");
        }
        jpql.append(" order by u.email"); 
        
        TypedQuery<AppUser> users = entityManager.createQuery(jpql.toString(), AppUser.class);
        if (active != null) {
            users.setParameter("active", active);
        }
        if (text != null) {
            users.setParameter("text", text);
        }        
        return users.getResultList().stream().map(this::toDto).filter(dto -> roleFilter == null || dto.getRoles().contains(roleFilter)).toList();
     }

    public AdminUserDto get(AuthenticatedUser admin, Long userId) {
        requireAdmin(admin);
        return toDto(findUser(userId));
    }

    public AdminUserDto create(AuthenticatedUser admin, AdminUserCreateDto data) {
        requireAdmin(admin);
        if (data == null) {
            throw ServiceException.validation("Faltan los datos del usuario.");
        }
        String nationalId = required(data.getNationalId(), "La cedula es obligatoria.");
        String email = normalizeEmail(data.getEmail());

        if (data.getPassword() == null || data.getPassword().length() < MIN_PASSWORD_LENGTH) {
            throw ServiceException.validation(
                    "La contraseña debe tener al menos " + MIN_PASSWORD_LENGTH + " caracteres.");
        }
        Set<String> roles = parseRoles(data.getRoles());

        if (emailExists(email)) {
            throw ServiceException.conflict("EMAIL_ALREADY_EXISTS", "Ya existe un usuario con ese email.");
        }
        if (nationalIdExists(nationalId)) {
            throw ServiceException.conflict("NATIONAL_ID_ALREADY_EXISTS", "Ya existe un usuario con esa cedula.");
        }
        AppUser user = new AppUser();
        user.setNationalId(nationalId);
        user.setEmail(email);
        user.setPasswordHash(passwordService.hashPassword(data.getPassword()));
        user.setActive(true);
        entityManager.persist(user);
        entityManager.flush(); // para tener el id

        for (String role : roles) {
            insertRole(user.getId(), role);
        }

        audit(admin, "USER_CREATED", user, "Roles: " + String.join(", ", roles));
        return toDto(user);
    }

    public AdminUserDto addRole(AuthenticatedUser admin, Long userId, String role) {
        requireAdmin(admin);
        String roleName = parseAssignableRole(role);
        AppUser user = findUser(userId);

        if (insertRole(user.getId(), roleName)) {
            audit(admin, "ROLE_ASSIGNED", user, "Rol " + roleName);
        }
        return toDto(user);
    }

    public AdminUserDto removeRole(AuthenticatedUser admin, Long userId, String role) {
        requireAdmin(admin);
        String roleName = parseRole(role);
        AppUser user = findUser(userId);

        if (Roles.ADMINISTRATOR.equals(roleName)) {
            if (user.getId().equals(admin.getId())) {
                throw selfModification();
            }
            if (user.isActive() && hasRole(user.getId(), Roles.ADMINISTRATOR)
                    && countActiveAdministrators() <= 1) {
                throw lastAdministrator();
            }
        }
        if (deleteRole(user.getId(), roleName)) {           // false = no lo tenia (idempotente)
            audit(admin, "ROLE_REMOVED", user, "Rol " + roleName);
        }
        return toDto(user);
    }
    
    @Override
    public AdminUserDto setActive(AuthenticatedUser admin, Long userId, Boolean active) {
        requireAdmin(admin);
        if (active == null) {
            throw ServiceException.validation("Falta el campo active (true o false).");
        }
        AppUser user = findUser(userId);
        if (user.isActive() == active) {
            return toDto(user);
        }
        if (!active) {
            if (user.getId().equals(admin.getId())) {
                throw selfModification();
            }
            if (hasRole(user.getId(), Roles.ADMINISTRATOR) && countActiveAdministrators() <= 1) {
                throw lastAdministrator();
            }
        }
        user.setActive(active);
        audit(admin, active ? "USER_ACTIVATED" : "USER_DEACTIVATED", user, null);
        return toDto(user);
    }

    @Override
    public List<AuditLogDto> listAuditLogs(AuthenticatedUser admin, String action, String entityType, String query) {
        requireAdmin(admin);

        List<AuditLog> logs = entityManager.createQuery(
                        "select a from AuditLog a order by a.performedAt desc, a.id desc",
                        AuditLog.class)
                .getResultList();

        String normalizedAction = action != null && !action.isBlank() ? action.trim().toUpperCase(Locale.ROOT) : null;
        String normalizedType = entityType != null && !entityType.isBlank() ? entityType.trim().toUpperCase(Locale.ROOT) : null;
        String search = query != null && !query.isBlank() ? query.trim().toLowerCase(Locale.ROOT) : null;

        List<AuditLogDto> result = new ArrayList<>();
        for (AuditLog log : logs) {
            if (normalizedAction != null && (log.getAction() == null || !log.getAction().equalsIgnoreCase(normalizedAction))) {
                continue;
            }
            if (normalizedType != null && !matchesEntityType(log.getEntityType(), normalizedType)) {
                continue;
            }
            if (search != null) {
                boolean matchBy = log.getPerformedBy() != null && log.getPerformedBy().toLowerCase(Locale.ROOT).contains(search);
                boolean matchDetails = log.getDetails() != null && log.getDetails().toLowerCase(Locale.ROOT).contains(search);
                boolean matchAction = log.getAction() != null && log.getAction().toLowerCase(Locale.ROOT).contains(search);
                if (!matchBy && !matchDetails && !matchAction) {
                    continue;
                }
            }
            result.add(new AuditLogDto(
                    log.getId(),
                    log.getAction(),
                    log.getEntityType(),
                    log.getEntityId(),
                    log.getPerformedBy(),
                    log.getPerformedAt() != null ? log.getPerformedAt().atZone(ZoneId.systemDefault()).toOffsetDateTime() : null,
                    log.getDetails()
            ));
        }
        return result;
    }

    private boolean matchesEntityType(String actual, String filter) {
        if (actual == null) {
            return false;
        }
        if ("USER".equalsIgnoreCase(filter) || AUDIT_ENTITY.equalsIgnoreCase(filter)) {
            return "USER".equalsIgnoreCase(actual) || AUDIT_ENTITY.equalsIgnoreCase(actual);
        }
        return actual.equalsIgnoreCase(filter);
    }
    
    private void requireAdmin(AuthenticatedUser admin) {
        // Segunda barrera, ademas del @RolesAllowed del Resource
        AccessControl.requireRole(admin, Roles.ADMINISTRATOR);
    }
    
    private boolean hasRole(Long userId, String role) {
        return findRoles(userId).contains(role);
    }
    private String parseRole(String role) {
        String name = role == null ? "" : role.trim().toUpperCase(Locale.ROOT);
        if (!ALL_ROLES.contains(name)) {
            throw ServiceException.validation("Rol invalido: " + role + ".");
        }
        return name;
    }

    private String parseAssignableRole(String role) {
        String name = parseRole(role);
        if (!ADMIN_ASSIGNABLE_ROLES.contains(name)) {
            throw ServiceException.validation(
                    "El rol " + name + " no lo asigna el administrador: solo ADMINISTRATOR, AUTHORITY u OFFICIAL.");
        }
        return name;
    }

    private Set<String> parseRoles(List<String> roles) {
        if (roles == null || roles.isEmpty()) {
            throw ServiceException.validation("Hay que indicar al menos un rol.");
        }
        Set<String> result = new LinkedHashSet<>();
        for (String role : roles) {
            result.add(parseAssignableRole(role));
        }
        return result;
    }
    
    private List<String> findRoles(Long userId) {
        List<?> rows = entityManager.createNativeQuery("""
                        select cast(r.role as text)
                        from app_user_role ur
                        join app_role r on r.id = ur.role_id
                        where ur.user_id = ?1
                        order by 1
                        """)
                .setParameter(1, userId)
                .getResultList();
        return rows.stream().map(Object::toString).toList();
    }
    
    private boolean insertRole(Long userId, String role) {
        return entityManager.createNativeQuery("""
                        insert into app_user_role (user_id, role_id)
                        select ?1, r.id from app_role r where cast(r.role as text) = ?2
                        on conflict (user_id, role_id) do nothing
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .executeUpdate() > 0;
    }

    private boolean deleteRole(Long userId, String role) {
        return entityManager.createNativeQuery("""
                        delete from app_user_role ur
                        using app_role r
                        where ur.role_id = r.id and ur.user_id = ?1 and cast(r.role as text) = ?2
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .executeUpdate() > 0;
    }

    private Long findCompanyId(Long userId) {
        List<?> rows = entityManager.createNativeQuery(
                        "select m.company_id from company_membership m where m.user_id = ?1")
                .setParameter(1, userId)
                .getResultList();
        return rows.isEmpty() ? null : ((Number) rows.get(0)).longValue();
    }
    
    private AppUser findUser(Long userId) {
        AppUser user = userId == null ? null : entityManager.find(AppUser.class, userId);
        if (user == null) {
            throw ServiceException.notFound("El usuario no existe.");
        }
        return user;
    }
    
    private String required(String value, String message) {
        if (value == null || value.isBlank()) {
            throw ServiceException.validation(message);
        }
        return value.trim();
    }
    
    private String normalizeEmail(String email) {
        String normalized = required(email, "El email es obligatorio.").toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(normalized).matches()) {
            throw ServiceException.validation("El email no tiene un formato valido.");
        }
        return normalized;
    }
    private boolean emailExists(String email) {
        return entityManager.createQuery(
                        "select count(u) from AppUser u where lower(u.email) = :email", Long.class)
                .setParameter("email", email)
                .getSingleResult() > 0;
    }

    private boolean nationalIdExists(String nationalId) {
        return entityManager.createQuery(
                        "select count(u) from AppUser u where u.nationalId = :nationalId", Long.class)
                .setParameter("nationalId", nationalId)
                .getSingleResult() > 0;
    }

    private void audit(AuthenticatedUser admin, String action, AppUser target, String extra) {
        String details = "Usuario " + target.getEmail() + " (cedula " + target.getNationalId() + ")"
                + (extra == null ? "" : ". " + extra);
        entityManager.persist(new AuditLog(action, AUDIT_ENTITY, target.getId(), admin.getEmail(), details));
    }
    
    private ServiceException selfModification() {
        return ServiceException.conflict("SELF_MODIFICATION_NOT_ALLOWED",
                "Un administrador no puede quitarse su propio rol ni desactivarse.");
    }

    
    private long countActiveAdministrators() {
        return ((Number) entityManager.createNativeQuery("""
                        select count(*)
                        from app_user u
                        join app_user_role ur on ur.user_id = u.id
                        join app_role r on r.id = ur.role_id
                        where cast(r.role as text) = 'ADMINISTRATOR' and u.active = true
                        """)
                .getSingleResult()).longValue();
    }
    private ServiceException lastAdministrator() {
        return ServiceException.conflict("LAST_ADMINISTRATOR",
                "No se puede dejar el sistema sin administradores.");
    }
    private AdminUserDto toDto(AppUser user) {
        return new AdminUserDto(
                user.getId(),
                user.getNationalId(),
                user.getEmail(),
                user.isActive(),
                findRoles(user.getId()),
                findCompanyId(user.getId()),
                user.getCreatedAt() == null ? null : user.getCreatedAt().toString());
    }
}
