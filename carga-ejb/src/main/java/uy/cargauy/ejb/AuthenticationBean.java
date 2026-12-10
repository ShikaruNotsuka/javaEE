package uy.cargauy.ejb;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import uy.cargauy.common.AuthException;
import uy.cargauy.common.AuthFailure;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.entity.AppUser;
import uy.cargauy.security.PasswordService;

@Stateless
public class AuthenticationBean implements AuthService {

    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Inject
    private PasswordService passwordService;

    @Override
    public AuthenticatedUser signup(String nationalId, String email, String plainPassword) {
        String normalizedNationalId = normalizeRequired(nationalId, "El documento es obligatorio.");
        String normalizedEmail = normalizeEmail(email);
        validatePassword(plainPassword);

        if (existsByNationalId(normalizedNationalId)) {
            throw new AuthException(AuthFailure.NATIONAL_ID_ALREADY_EXISTS, "Ya existe un usuario con ese documento.");
        }

        if (existsByEmail(normalizedEmail)) {
            throw new AuthException(AuthFailure.EMAIL_ALREADY_EXISTS, "Ya existe un usuario con ese email.");
        }

        AppUser user = new AppUser();
        user.setNationalId(normalizedNationalId);
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordService.hashPassword(plainPassword));
        user.setActive(true);

        entityManager.persist(user);
        entityManager.flush();

        return toAuthenticatedUser(user);
    }

    @Override
    public AuthenticatedUser login(String email, String plainPassword) {
        String normalizedEmail = normalizeEmail(email);

        if (plainPassword == null || plainPassword.isBlank()) {
            throw invalidCredentials();
        }

        Optional<AppUser> user = findByEmail(normalizedEmail);
        if (user.isEmpty() || !passwordService.verifyPassword(plainPassword, user.get().getPasswordHash())) {
            throw invalidCredentials();
        }

        if (!user.get().isActive()) {
            throw new AuthException(AuthFailure.ACCOUNT_DISABLED, "Tu cuenta fue desactivada. Contactate con un administrador.");
        }

        return toAuthenticatedUser(user.get());
    }

    @Override
    public AuthenticatedUser findById(Long userId) {
        if (userId == null) {
            return null;
        }
        AppUser user = entityManager.find(AppUser.class, userId);
        return user == null ? null : toAuthenticatedUser(user);
    }

    private Optional<AppUser> findByEmail(String email) {
        return entityManager
                .createQuery("""
                        select u
                        from AppUser u
                        where lower(u.email) = :email
                        """, AppUser.class)
                .setParameter("email", email)
                .setMaxResults(1)
                .getResultStream()
                .findFirst();
    }

    private boolean existsByEmail(String email) {
        return entityManager
                .createQuery("select count(u) from AppUser u where lower(u.email) = :email", Long.class)
                .setParameter("email", email)
                .getSingleResult() > 0;
    }

    private boolean existsByNationalId(String nationalId) {
        return entityManager
                .createQuery("select count(u) from AppUser u where u.nationalId = :nationalId", Long.class)
                .setParameter("nationalId", nationalId)
                .getSingleResult() > 0;
    }

    private String normalizeEmail(String email) {
        String normalizedEmail = normalizeRequired(email, "El email es obligatorio.").toLowerCase(Locale.ROOT);

        if (!EMAIL_PATTERN.matcher(normalizedEmail).matches()) {
            throw new AuthException(AuthFailure.VALIDATION_ERROR, "El email no tiene un formato valido.");
        }

        return normalizedEmail;
    }

    private String normalizeRequired(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new AuthException(AuthFailure.VALIDATION_ERROR, message);
        }

        return value.trim();
    }

    private void validatePassword(String plainPassword) {
        if (plainPassword == null || plainPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new AuthException(
                    AuthFailure.VALIDATION_ERROR,
                    "El password debe tener al menos " + MIN_PASSWORD_LENGTH + " caracteres."
            );
        }
    }

    private AuthException invalidCredentials() {
        return new AuthException(AuthFailure.INVALID_CREDENTIALS, "Email o password incorrectos.");
    }

    private AuthenticatedUser toAuthenticatedUser(AppUser user) {
        return new AuthenticatedUser(user.getId(), user.getNationalId(), user.getEmail(), user.isActive(), findRoles(user.getId()), findCompanyId(user.getId()));
    }
    private List<String> findRoles(Long userId) {
        List<?> rows = entityManager.createNativeQuery("""
                        select cast(r.role as text)
                        from app_user_role ur
                        join app_role r on r.id = ur.role_id
                        where ur.user_id = ?1
                        """)
                .setParameter(1, userId)
                .getResultList();

        return rows.stream().map(Object::toString).toList();
    }
    private Long findCompanyId(Long userId) {
        List<?> rows = entityManager.createNativeQuery(
                        "select m.company_id from company_membership m where m.user_id = ?1")
                .setParameter(1, userId)
                .getResultList();

        return rows.isEmpty() ? null : ((Number) rows.get(0)).longValue();
    }    
}
