package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.AdminUserCreateDto;
import uy.cargauy.common.dto.AdminUserDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.security.PasswordService;

/**
 * U3b: reglas del administrador (U2) en el EJB, sin WildFly ni base de datos.
 * La "base" son los mapas de abajo; un EntityManager falso responde las consultas del bean.
 */
class AdminUserBeanTest {

    private static final Long COMPANY_A = 1L;

    // "Base de datos" en memoria
    private Map<Long, AppUser> users;
    private Map<Long, Set<String>> roles;
    private Map<Long, Long> memberships;      // userId -> companyId
    private List<AuditLog> audits;
    private long nextId;

    private AdminUserBean bean;

    // Usuarios de partida
    private AppUser admin;          // id 1, ADMINISTRATOR
    private AppUser responsible;    // id 2, RESPONSIBLE de la empresa A
    private AppUser driver;         // id 3, DRIVER de la empresa A
    private AuthenticatedUser caller;

    @BeforeEach
    void setUp() {
        users = new LinkedHashMap<>();
        roles = new HashMap<>();
        memberships = new HashMap<>();
        audits = new ArrayList<>();
        nextId = 1;

        bean = new AdminUserBean();
        setField(bean, "entityManager", inMemoryEntityManager());
        setField(bean, "passwordService", fakePasswordService());

        admin = addUser("11111111", "admin@test.uy", true, Roles.ADMINISTRATOR);
        responsible = addUser("22222222", "responsable@test.uy", true, Roles.RESPONSIBLE);
        driver = addUser("33333333", "chofer@test.uy", true, Roles.DRIVER);
        memberships.put(responsible.getId(), COMPANY_A);
        memberships.put(driver.getId(), COMPANY_A);

        caller = authenticated(admin);
    }

    // ------------------------------------------------------------------
    // Acceso
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un usuario que no es ADMINISTRATOR no puede usar ninguna operacion (el EJB tambien controla)")
    void nonAdminIsRejectedByTheBean() {
        AuthenticatedUser notAdmin = authenticated(driver);
        Long id = responsible.getId();

        assertThrows(AccessDeniedException.class, () -> bean.list(notAdmin, null, null, null));
        assertThrows(AccessDeniedException.class, () -> bean.get(notAdmin, id));
        assertThrows(AccessDeniedException.class, () -> bean.create(notAdmin, newUser("44444444", "x@test.uy", Roles.OFFICIAL)));
        assertThrows(AccessDeniedException.class, () -> bean.addRole(notAdmin, id, Roles.OFFICIAL));
        assertThrows(AccessDeniedException.class, () -> bean.removeRole(notAdmin, id, Roles.RESPONSIBLE));
        assertThrows(AccessDeniedException.class, () -> bean.setActive(notAdmin, id, false));
        assertTrue(audits.isEmpty());
    }

    // ------------------------------------------------------------------
    // Alta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Alta: crea un usuario interno (ADMINISTRATOR, AUTHORITY u OFFICIAL), activo, sin empresa y con contraseña hasheada")
    void createsInternalUser() {
        AdminUserDto created = bean.create(caller, newUser("44444444", "nuevo@test.uy", Roles.OFFICIAL));

        assertNotEquals(null, created.getId());
        assertEquals("nuevo@test.uy", created.getEmail());
        assertTrue(created.isActive());
        assertEquals(List.of(Roles.OFFICIAL), created.getRoles());
        assertNull(created.getCompanyId());
        assertEquals("hash:inicial123", users.get(created.getId()).getPasswordHash());
    }

    @Test
    @DisplayName("Alta: normaliza el email (minusculas, sin espacios) y acepta roles en minusculas sin repetirlos")
    void normalizesEmailAndRoles() {
        AdminUserCreateDto data = newUser(" 44444444 ", "  Nuevo@Test.UY ", "official");
        data.setRoles(List.of("official", "AUTHORITY", "Official"));

        AdminUserDto created = bean.create(caller, data);

        assertEquals("nuevo@test.uy", created.getEmail());
        assertEquals("44444444", created.getNationalId());
        assertEquals(List.of(Roles.AUTHORITY, Roles.OFFICIAL), created.getRoles());
    }

    @Test
    @DisplayName("Alta: queda en la auditoria como USER_CREATED, hecha por el administrador")
    void creationIsAudited() {
        AdminUserDto created = bean.create(caller, newUser("44444444", "nuevo@test.uy", Roles.OFFICIAL));

        assertEquals(1, audits.size());
        AuditLog log = audits.get(0);
        assertEquals("USER_CREATED", log.getAction());
        assertEquals("APP_USER", log.getEntityType());
        assertEquals(created.getId(), log.getEntityId());
        assertEquals("admin@test.uy", log.getPerformedBy());
        assertTrue(log.getDetails().contains("OFFICIAL"));
    }

    @Test
    @DisplayName("Alta: email repetido (sin importar mayusculas) -> 409 EMAIL_ALREADY_EXISTS, sin crear ni auditar")
    void duplicateEmailIsRejected() {
        assertServiceError(ServiceException.Type.CONFLICT, "EMAIL_ALREADY_EXISTS",
                () -> bean.create(caller, newUser("44444444", "CHOFER@test.uy", Roles.OFFICIAL)));
        assertEquals(3, users.size());
        assertTrue(audits.isEmpty());
    }

    @Test
    @DisplayName("Alta: cedula repetida -> 409 NATIONAL_ID_ALREADY_EXISTS")
    void duplicateNationalIdIsRejected() {
        assertServiceError(ServiceException.Type.CONFLICT, "NATIONAL_ID_ALREADY_EXISTS",
                () -> bean.create(caller, newUser("33333333", "otro@test.uy", Roles.OFFICIAL)));
    }

    @Test
    @DisplayName("Alta: datos invalidos o roles de empresa (RESPONSIBLE, DRIVER) -> 400 VALIDATION_ERROR")
    void invalidDataIsRejected() {
        assertValidation(() -> bean.create(caller, null));
        assertValidation(() -> bean.create(caller, newUser(null, "a@test.uy", Roles.OFFICIAL)));
        assertValidation(() -> bean.create(caller, newUser("44444444", null, Roles.OFFICIAL)));
        assertValidation(() -> bean.create(caller, newUser("44444444", "no-es-un-email", Roles.OFFICIAL)));
        assertValidation(() -> bean.create(caller, newUser("44444444", "a@test.uy", "JEFE")));
        assertValidation(() -> bean.create(caller, newUser("44444444", "a@test.uy", Roles.RESPONSIBLE)));
        assertValidation(() -> bean.create(caller, newUser("44444444", "a@test.uy", Roles.DRIVER)));

        AdminUserCreateDto shortPassword = newUser("44444444", "a@test.uy", Roles.OFFICIAL);
        shortPassword.setPassword("123");
        assertValidation(() -> bean.create(caller, shortPassword));

        AdminUserCreateDto noRoles = newUser("44444444", "a@test.uy", Roles.OFFICIAL);
        noRoles.setRoles(List.of());
        assertValidation(() -> bean.create(caller, noRoles));

        AdminUserCreateDto nullRoles = newUser("44444444", "a@test.uy", Roles.OFFICIAL);
        nullRoles.setRoles(null);
        assertValidation(() -> bean.create(caller, nullRoles));

        assertEquals(3, users.size());
        assertTrue(audits.isEmpty());
    }

    // ------------------------------------------------------------------
    // Consultas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Listar sin filtros: todos, ordenados por email, con roles y empresa")
    void listsAllUsersOrderedByEmail() {
        List<AdminUserDto> list = bean.list(caller, null, null, null);

        assertEquals(List.of("admin@test.uy", "chofer@test.uy", "responsable@test.uy"), emails(list));
        AdminUserDto chofer = list.get(1);
        assertEquals(List.of(Roles.DRIVER), chofer.getRoles());
        assertEquals(COMPANY_A, chofer.getCompanyId());
    }

    @Test
    @DisplayName("Listar: filtros por rol, por estado y buscador por email o cedula (sin distinguir mayusculas)")
    void listFilters() {
        driver.setActive(false);

        assertEquals(List.of("chofer@test.uy"), emails(bean.list(caller, "driver", null, null)));
        assertEquals(List.of("chofer@test.uy"), emails(bean.list(caller, null, false, null)));
        assertEquals(List.of("admin@test.uy", "responsable@test.uy"), emails(bean.list(caller, null, true, null)));
        assertEquals(List.of("responsable@test.uy"), emails(bean.list(caller, null, null, "RESPON")));
        assertEquals(List.of("chofer@test.uy"), emails(bean.list(caller, null, null, "3333")));
        assertEquals(List.of(), emails(bean.list(caller, Roles.DRIVER, true, null)));
        assertValidation(() -> bean.list(caller, "JEFE", null, null));
    }

    @Test
    @DisplayName("Ver un usuario: existe -> sus datos; no existe -> 404 NOT_FOUND")
    void getUser() {
        assertEquals("responsable@test.uy", bean.get(caller, responsible.getId()).getEmail());
        assertServiceError(ServiceException.Type.NOT_FOUND, "NOT_FOUND", () -> bean.get(caller, 999L));
        assertServiceError(ServiceException.Type.NOT_FOUND, "NOT_FOUND", () -> bean.get(caller, null));
    }

    // ------------------------------------------------------------------
    // Roles
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Agregar un rol: lo agrega y audita ROLE_ASSIGNED; repetirlo no cambia ni audita")
    void addRoleIsIdempotent() {
        AdminUserDto first = bean.addRole(caller, driver.getId(), "authority");
        AdminUserDto second = bean.addRole(caller, driver.getId(), Roles.AUTHORITY);

        assertTrue(first.getRoles().contains(Roles.AUTHORITY));
        assertEquals(first.getRoles(), second.getRoles());
        assertEquals(List.of("ROLE_ASSIGNED"), actions());
        assertTrue(audits.get(0).getDetails().contains(Roles.AUTHORITY));
    }

    @Test
    @DisplayName("Quitar un rol: lo quita y audita ROLE_REMOVED; repetirlo no cambia ni audita")
    void removeRoleIsIdempotent() {
        AdminUserDto first = bean.removeRole(caller, driver.getId(), Roles.DRIVER);
        AdminUserDto second = bean.removeRole(caller, driver.getId(), Roles.DRIVER);

        assertEquals(List.of(), first.getRoles());
        assertEquals(List.of(), second.getRoles());
        assertEquals(List.of("ROLE_REMOVED"), actions());
    }

    @Test
    @DisplayName("Roles: rol inexistente -> 400; usuario inexistente -> 404")
    void invalidRoleOrUser() {
        assertValidation(() -> bean.addRole(caller, driver.getId(), "JEFE"));
        assertValidation(() -> bean.removeRole(caller, driver.getId(), null));
        assertServiceError(ServiceException.Type.NOT_FOUND, "NOT_FOUND", () -> bean.addRole(caller, 999L, Roles.OFFICIAL));
        assertTrue(audits.isEmpty());
    }

    @Test
    @DisplayName("El administrador no asigna RESPONSIBLE ni DRIVER por PUT /roles/{role} -> 400 VALIDATION_ERROR")
    void cannotAssignCompanyRolesDirectly() {
        assertValidation(() -> bean.addRole(caller, driver.getId(), Roles.RESPONSIBLE));
        assertValidation(() -> bean.addRole(caller, responsible.getId(), Roles.DRIVER));
        assertFalse(roles.get(driver.getId()).contains(Roles.RESPONSIBLE));
        assertFalse(roles.get(responsible.getId()).contains(Roles.DRIVER));
        assertTrue(audits.isEmpty());
    }

    // ------------------------------------------------------------------
    // Reglas del administrador
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un administrador no puede quitarse su propio rol ADMINISTRATOR -> 409 SELF_MODIFICATION_NOT_ALLOWED")
    void cannotRemoveOwnAdminRole() {
        bean.addRole(caller, driver.getId(), Roles.ADMINISTRATOR);     // hay otro admin: igual no puede
        audits.clear();

        assertServiceError(ServiceException.Type.CONFLICT, "SELF_MODIFICATION_NOT_ALLOWED",
                () -> bean.removeRole(caller, admin.getId(), Roles.ADMINISTRATOR));
        assertTrue(roles.get(admin.getId()).contains(Roles.ADMINISTRATOR));
        assertTrue(audits.isEmpty());
    }

    @Test
    @DisplayName("Un administrador SI puede quitarse otro rol propio que no sea ADMINISTRATOR")
    void canRemoveOtherOwnRole() {
        bean.addRole(caller, admin.getId(), Roles.OFFICIAL);

        AdminUserDto updated = bean.removeRole(caller, admin.getId(), Roles.OFFICIAL);

        assertEquals(List.of(Roles.ADMINISTRATOR), updated.getRoles());
    }

    @Test
    @DisplayName("Un administrador no puede desactivarse a si mismo -> 409 SELF_MODIFICATION_NOT_ALLOWED")
    void cannotDeactivateItself() {
        assertServiceError(ServiceException.Type.CONFLICT, "SELF_MODIFICATION_NOT_ALLOWED",
                () -> bean.setActive(caller, admin.getId(), false));
        assertTrue(admin.isActive());
    }

    @Test
    @DisplayName("Con dos administradores, uno puede quitarle el rol al otro")
    void adminCanRemoveAnotherAdmin() {
        bean.addRole(caller, driver.getId(), Roles.ADMINISTRATOR);

        AdminUserDto updated = bean.removeRole(caller, driver.getId(), Roles.ADMINISTRATOR);

        assertFalse(updated.getRoles().contains(Roles.ADMINISTRATOR));
    }

    @Test
    @DisplayName("Ultimo administrador: no se le puede quitar el rol ni desactivar -> 409 LAST_ADMINISTRATOR")
    void lastAdministratorIsProtected() {
        // Por la API no se llega aca (quien llama ya es un admin activo). Se simula un pedido con datos
        // viejos o simultaneo: quien llama dice ser admin, pero en la base el unico admin activo es otro.
        AuthenticatedUser staleCaller = new AuthenticatedUser(99L, "99999999", "viejo@test.uy", true,
                List.of(Roles.ADMINISTRATOR), null);

        assertServiceError(ServiceException.Type.CONFLICT, "LAST_ADMINISTRATOR",
                () -> bean.removeRole(staleCaller, admin.getId(), Roles.ADMINISTRATOR));
        assertServiceError(ServiceException.Type.CONFLICT, "LAST_ADMINISTRATOR",
                () -> bean.setActive(staleCaller, admin.getId(), false));
        assertTrue(admin.isActive());
        assertTrue(roles.get(admin.getId()).contains(Roles.ADMINISTRATOR));
        assertTrue(audits.isEmpty());
    }

    @Test
    @DisplayName("Un administrador desactivado no cuenta como activo: el otro sigue siendo el ultimo")
    void inactiveAdminDoesNotCount() {
        bean.addRole(caller, driver.getId(), Roles.ADMINISTRATOR);
        bean.setActive(caller, driver.getId(), false);
        AuthenticatedUser staleCaller = new AuthenticatedUser(99L, "99999999", "viejo@test.uy", true,
                List.of(Roles.ADMINISTRATOR), null);

        assertServiceError(ServiceException.Type.CONFLICT, "LAST_ADMINISTRATOR",
                () -> bean.setActive(staleCaller, admin.getId(), false));
    }

    // ------------------------------------------------------------------
    // Estado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Desactivar: queda inactivo y se audita USER_DEACTIVATED; repetirlo no audita")
    void deactivateIsIdempotent() {
        AdminUserDto first = bean.setActive(caller, driver.getId(), false);
        AdminUserDto second = bean.setActive(caller, driver.getId(), false);

        assertFalse(first.isActive());
        assertFalse(second.isActive());
        assertFalse(driver.isActive());
        assertEquals(List.of("USER_DEACTIVATED"), actions());
    }

    @Test
    @DisplayName("Reactivar: vuelve activo con los mismos roles y se audita USER_ACTIVATED")
    void reactivateKeepsRoles() {
        bean.setActive(caller, driver.getId(), false);

        AdminUserDto updated = bean.setActive(caller, driver.getId(), true);

        assertTrue(updated.isActive());
        assertEquals(List.of(Roles.DRIVER), updated.getRoles());
        assertEquals(List.of("USER_DEACTIVATED", "USER_ACTIVATED"), actions());
    }

    @Test
    @DisplayName("Estado: sin el campo active -> 400; usuario inexistente -> 404")
    void invalidStatusRequest() {
        assertValidation(() -> bean.setActive(caller, driver.getId(), null));
        assertServiceError(ServiceException.Type.NOT_FOUND, "NOT_FOUND", () -> bean.setActive(caller, 999L, false));
        assertTrue(driver.isActive());
    }

    // ------------------------------------------------------------------
    // Ayudas de los tests
    // ------------------------------------------------------------------

    private AppUser addUser(String nationalId, String email, boolean active, String... userRoles) {
        AppUser user = new AppUser();
        user.setNationalId(nationalId);
        user.setEmail(email);
        user.setPasswordHash("hash");
        user.setActive(active);
        store(user);
        roles.put(user.getId(), new LinkedHashSet<>(List.of(userRoles)));
        return user;
    }

    private void store(AppUser user) {
        if (user.getId() == null) {
            setField(user, "id", nextId++);
        }
        users.put(user.getId(), user);
        roles.putIfAbsent(user.getId(), new LinkedHashSet<>());
    }

    private AuthenticatedUser authenticated(AppUser user) {
        return new AuthenticatedUser(user.getId(), user.getNationalId(), user.getEmail(), user.isActive(),
                List.copyOf(roles.get(user.getId())), memberships.get(user.getId()));
    }

    private static AdminUserCreateDto newUser(String nationalId, String email, String role) {
        AdminUserCreateDto data = new AdminUserCreateDto();
        data.setNationalId(nationalId);
        data.setEmail(email);
        data.setPassword("inicial123");
        data.setRoles(List.of(role));
        return data;
    }

    private List<String> actions() {
        return audits.stream().map(AuditLog::getAction).toList();
    }

    private static List<String> emails(List<AdminUserDto> list) {
        return list.stream().map(AdminUserDto::getEmail).toList();
    }

    private static void assertValidation(Executable action) {
        assertServiceError(ServiceException.Type.VALIDATION, "VALIDATION_ERROR", action);
    }

    private static void assertServiceError(ServiceException.Type type, String code, Executable action) {
        ServiceException exception = assertThrows(ServiceException.class, action);
        assertEquals(type, exception.getType());
        assertEquals(code, exception.getCode());
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("No se pudo asignar el campo " + name, exception);
        }
    }

    /** No hashea de verdad (PBKDF2 es lento): alcanza con ver que no se guarda la contraseña tal cual. */
    private static PasswordService fakePasswordService() {
        return new PasswordService() {
            @Override
            public String hashPassword(String plainPassword) {
                return "hash:" + plainPassword;
            }
        };
    }

    // ------------------------------------------------------------------
    // EntityManager falso: responde las consultas que usa AdminUserBean
    // ------------------------------------------------------------------

    private EntityManager inMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> users.get((Long) args[1]);
                    case "persist" -> {
                        if (args[0] instanceof AppUser user) {
                            store(user);
                        } else if (args[0] instanceof AuditLog log) {
                            audits.add(log);
                        }
                        yield null;
                    }
                    case "flush" -> null;
                    case "createQuery" -> jpqlQuery((String) args[0]);
                    case "createNativeQuery" -> nativeQuery((String) args[0]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private TypedQuery<?> jpqlQuery(String jpql) {
        Map<Object, Object> params = new HashMap<>();
        return (TypedQuery<?>) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] { TypedQuery.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        params.put(args[0], args[1]);
                        yield proxy;
                    }
                    case "getSingleResult" -> {
                        if (jpql.contains("lower(u.email) = :email")) {
                            yield users.values().stream()
                                    .filter(u -> u.getEmail().toLowerCase(Locale.ROOT).equals(params.get("email")))
                                    .count();
                        }
                        if (jpql.contains("u.nationalId = :nationalId")) {
                            yield users.values().stream()
                                    .filter(u -> u.getNationalId().equals(params.get("nationalId")))
                                    .count();
                        }
                        throw new UnsupportedOperationException(jpql);
                    }
                    case "getResultList" -> {
                        if (!jpql.startsWith("select u from AppUser u")) {
                            throw new UnsupportedOperationException(jpql);
                        }
                        yield users.values().stream()
                                .filter(u -> !params.containsKey("active") || u.isActive() == (Boolean) params.get("active"))
                                .filter(u -> !params.containsKey("text") || matches(u, (String) params.get("text")))
                                .sorted(Comparator.comparing(AppUser::getEmail))
                                .toList();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static boolean matches(AppUser user, String likePattern) {
        String text = likePattern.replace("%", "");
        return user.getEmail().toLowerCase(Locale.ROOT).contains(text) || user.getNationalId().contains(text);
    }

    private Query nativeQuery(String sql) {
        Map<Object, Object> params = new HashMap<>();
        return (Query) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[] { Query.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        params.put(args[0], args[1]);
                        yield proxy;
                    }
                    case "executeUpdate" -> {
                        Long userId = (Long) params.get(1);
                        String role = (String) params.get(2);
                        if (sql.contains("insert into app_user_role")) {
                            yield roles.get(userId).add(role) ? 1 : 0;
                        }
                        if (sql.contains("delete from app_user_role")) {
                            yield roles.get(userId).remove(role) ? 1 : 0;
                        }
                        throw new UnsupportedOperationException(sql);
                    }
                    case "getSingleResult" -> {
                        if (sql.contains("'ADMINISTRATOR' and u.active")) {
                            yield users.values().stream()
                                    .filter(u -> u.isActive() && roles.get(u.getId()).contains(Roles.ADMINISTRATOR))
                                    .count();
                        }
                        throw new UnsupportedOperationException(sql);
                    }
                    case "getResultList" -> {
                        Long userId = (Long) params.get(1);
                        if (sql.contains("select m.company_id")) {
                            yield memberships.containsKey(userId) ? List.of(memberships.get(userId)) : List.of();
                        }
                        if (sql.contains("select cast(r.role as text)")) {
                            yield roles.get(userId).stream().sorted().toList();
                        }
                        throw new UnsupportedOperationException(sql);
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
