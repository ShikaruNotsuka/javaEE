package uy.cargauy.ejb;

import java.util.Locale;
import java.util.logging.Logger;

import jakarta.annotation.PostConstruct;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import uy.cargauy.entity.AppUser;
import uy.cargauy.security.PasswordService;

/**
 * U1: crea el primer ADMINISTRATOR al desplegar, a partir de variables de entorno.
 * Solo actua si las tres variables BOOTSTRAP_ADMIN_* estan definidas
 * y todavia no hay ningun administrador activo.
 */
@Singleton
@Startup
public class AdminBootstrapBean {

    private static final Logger LOG = Logger.getLogger(AdminBootstrapBean.class.getName());
    private static final int MIN_PASSWORD_LENGTH = 8;

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Inject
    private PasswordService passwordService;

    
    @PostConstruct
    void bootstrap() {
        String email = env("BOOTSTRAP_ADMIN_EMAIL");
        String nationalId = env("BOOTSTRAP_ADMIN_NATIONAL_ID");
        String password = System.getenv("BOOTSTRAP_ADMIN_PASSWORD");

        if (email == null || nationalId == null || password == null || password.isBlank()) {
            LOG.info("Bootstrap de administrador: variables BOOTSTRAP_ADMIN_* no definidas, no se hace nada.");
            return;
        }
        email = email.toLowerCase(Locale.ROOT);

        if (countActiveAdministrators() > 0) {
            LOG.info("Bootstrap de administrador: ya existe un administrador activo, no se hace nada.");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            LOG.warning("Bootstrap de administrador: BOOTSTRAP_ADMIN_PASSWORD debe tener al menos "
                    + MIN_PASSWORD_LENGTH + " caracteres. No se creo el administrador.");
            return;
        }
        if (userExists(email, nationalId)) {
            // Por seguridad NO se promueve una cuenta existente: alguien podria haberse
            // registrado antes con ese email para quedarse con el rol.
            LOG.warning("Bootstrap de administrador: ya existe un usuario con ese email o documento. "
                    + "No se le da el rol; elegir otro email o usar scripts/dev/create-admin.sql.");
            return;
        }

        AppUser admin = new AppUser();
        admin.setEmail(email);
        admin.setNationalId(nationalId);
        admin.setPasswordHash(passwordService.hashPassword(password));
        admin.setActive(true);
        entityManager.persist(admin);
        entityManager.flush(); // para tener el id

        entityManager.createNativeQuery("""
                        insert into app_user_role (user_id, role_id)
                        select ?1, r.id from app_role r where r.role = 'ADMINISTRATOR'
                        """)
                .setParameter(1, admin.getId())
                .executeUpdate();

        LOG.info("Bootstrap de administrador: se creo el administrador " + email + ".");
    }

    private long countActiveAdministrators() {
        Number count = (Number) entityManager.createNativeQuery("""
                        select count(*)
                        from app_user u
                        join app_user_role ur on ur.user_id = u.id
                        join app_role r on r.id = ur.role_id
                        where r.role = 'ADMINISTRATOR' and u.active = true
                        """)
                .getSingleResult();
        return count.longValue();
    }

    private boolean userExists(String email, String nationalId) {
        return entityManager.createQuery("""
                        select count(u) from AppUser u
                        where lower(u.email) = :email or u.nationalId = :nationalId
                        """, Long.class)
                .setParameter("email", email)
                .setParameter("nationalId", nationalId)
                .getSingleResult() > 0;
    }

    private static String env(String name) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? null : value.trim();
    }
}