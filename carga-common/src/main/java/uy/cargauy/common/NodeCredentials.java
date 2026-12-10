package uy.cargauy.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Credenciales de los nodos periféricos (CU-14, docs/decision-nodos.md sección 3.1).
 * Formato: "<nodeId>.<secreto>". En la base solo se guarda el SHA-256 del secreto.
 */
public final class NodeCredentials {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int SECRET_BYTES = 32;
    private static final Pattern SECRET_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    private NodeCredentials() {
    }

    /** Secreto aleatorio: 32 bytes en Base64 URL, sin relleno (43 caracteres). */
    public static String newSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Credencial que se le muestra una sola vez al administrador. */
    public static String format(long nodeId, String secret) {
        return nodeId + "." + secret;
    }

    /** SHA-256 del secreto, en hexadecimal (64 caracteres). Es lo único que va a la base. */
    public static String hash(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    /** Compara en tiempo constante el secreto recibido con el hash guardado. */
    public static boolean matches(String secret, String storedHash) {
        if (secret == null || storedHash == null) {
            return false;
        }
        return MessageDigest.isEqual(
                hash(secret).getBytes(StandardCharsets.US_ASCII),
                storedHash.getBytes(StandardCharsets.US_ASCII));
    }

    /** Separa "<id>.<secreto>". Devuelve null si el formato no es válido. */
    public static Parsed parse(String credential) {
        if (credential == null) {
            return null;
        }
        int dot = credential.indexOf('.');
        if (dot <= 0 || dot == credential.length() - 1) {
            return null;
        }
        String idPart = credential.substring(0, dot);
        String secret = credential.substring(dot + 1);
        if (!idPart.chars().allMatch(Character::isDigit) || !SECRET_PATTERN.matcher(secret).matches()) {
            return null;
        }
        try {
            long nodeId = Long.parseLong(idPart);
            return nodeId > 0 ? new Parsed(nodeId, secret) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record Parsed(long nodeId, String secret) {
    }
}