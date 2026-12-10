package uy.cargauy.security;

import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Base64;
import java.util.Map;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.security.enterprise.identitystore.Pbkdf2PasswordHash;

@ApplicationScoped
public class JakartaPbkdf2PasswordHash implements Pbkdf2PasswordHash {

    private static final String DEFAULT_ALGORITHM = "PBKDF2WithHmacSHA256";
    private static final int DEFAULT_ITERATIONS = 2048;
    private static final int DEFAULT_SALT_SIZE_BYTES = 32;
    private static final int DEFAULT_KEY_SIZE_BYTES = 32;

    private final SecureRandom secureRandom = new SecureRandom();

    private String algorithm = DEFAULT_ALGORITHM;
    private int iterations = DEFAULT_ITERATIONS;
    private int saltSizeBytes = DEFAULT_SALT_SIZE_BYTES;
    private int keySizeBytes = DEFAULT_KEY_SIZE_BYTES;

    @Override
    public void initialize(Map<String, String> parameters) {
        algorithm = parameters.getOrDefault("Pbkdf2PasswordHash.Algorithm", DEFAULT_ALGORITHM);
        iterations = parseInt(parameters, "Pbkdf2PasswordHash.Iterations", DEFAULT_ITERATIONS);
        saltSizeBytes = parseInt(parameters, "Pbkdf2PasswordHash.SaltSizeBytes", DEFAULT_SALT_SIZE_BYTES);
        keySizeBytes = parseInt(parameters, "Pbkdf2PasswordHash.KeySizeBytes", DEFAULT_KEY_SIZE_BYTES);
    }

    @Override
    public String generate(char[] password) {
        byte[] salt = new byte[saltSizeBytes];
        secureRandom.nextBytes(salt);

        byte[] hash = pbkdf2(password, algorithm, iterations, salt, keySizeBytes);

        return algorithm
                + ":"
                + iterations
                + ":"
                + Base64.getEncoder().encodeToString(salt)
                + ":"
                + Base64.getEncoder().encodeToString(hash);
    }

    @Override
    public boolean verify(char[] password, String hashedPassword) {
        String[] parts = hashedPassword == null ? new String[0] : hashedPassword.split(":");
        if (parts.length != 4) {
            return false;
        }

        String storedAlgorithm = parts[0];
        int storedIterations = parseInt(parts[1]);
        byte[] storedSalt = decodeBase64(parts[2]);
        byte[] storedHash = decodeBase64(parts[3]);

        if (storedIterations <= 0 || storedSalt.length == 0 || storedHash.length == 0) {
            return false;
        }

        byte[] candidateHash = pbkdf2(
                password,
                storedAlgorithm,
                storedIterations,
                storedSalt,
                storedHash.length
        );

        return java.security.MessageDigest.isEqual(candidateHash, storedHash);
    }

    private byte[] pbkdf2(char[] password, String algorithm, int iterations, byte[] salt, int keySizeBytes) {
        try {
            PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keySizeBytes * Byte.SIZE);
            try {
                return SecretKeyFactory.getInstance(algorithm).generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        } catch (NoSuchAlgorithmException | InvalidKeySpecException exception) {
            throw new IllegalStateException("No se pudo generar el hash PBKDF2.", exception);
        }
    }

    private int parseInt(Map<String, String> parameters, String key, int defaultValue) {
        return parseInt(parameters.getOrDefault(key, String.valueOf(defaultValue)));
    }

    private int parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private byte[] decodeBase64(String value) {
        try {
            return Base64.getDecoder().decode(value);
        } catch (IllegalArgumentException exception) {
            return new byte[0];
        }
    }
}
