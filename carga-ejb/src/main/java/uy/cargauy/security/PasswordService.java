package uy.cargauy.security;

import java.util.Arrays;
import java.util.Map;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.Pbkdf2PasswordHash;

@ApplicationScoped
public class PasswordService {

    private static final Map<String, String> HASH_PARAMETERS = Map.of(
            "Pbkdf2PasswordHash.Algorithm", "PBKDF2WithHmacSHA512",
            "Pbkdf2PasswordHash.Iterations", "210000",
            "Pbkdf2PasswordHash.SaltSizeBytes", "32",
            "Pbkdf2PasswordHash.KeySizeBytes", "32"
    );

    @Inject
    private Pbkdf2PasswordHash passwordHash;

    @PostConstruct
    void initialize() {
        passwordHash.initialize(HASH_PARAMETERS);
    }

    public String hashPassword(String plainPassword) {
        if (plainPassword == null || plainPassword.isBlank()) {
            throw new IllegalArgumentException("Password must not be empty.");
        }

        char[] password = plainPassword.toCharArray();
        try {
            return passwordHash.generate(password);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    public boolean verifyPassword(String plainPassword, String storedHash) {
        if (plainPassword == null || storedHash == null || storedHash.isBlank()) {
            return false;
        }

        char[] password = plainPassword.toCharArray();
        try {
            return passwordHash.verify(password, storedHash);
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}
