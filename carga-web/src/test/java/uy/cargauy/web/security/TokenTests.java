package uy.cargauy.web.security;
 
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
 
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
 
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
 
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
 
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;

class TokenTests {
	private static final String SECRET = "clave-de-prueba-para-tests-con-mas-de-32-caracteres";
	private static final String OTHER_SECRET = "otra-clave-distinta-para-tests-tambien-larga-123";
	
    private TokenService tokenService;
    private AuthenticatedUser responsible;
    
    @BeforeEach
    void setUp() {
        // Se ejecuta antes de CADA test: arranca siempre desde cero
        tokenService = new TokenService(SECRET, Duration.ofHours(12));
        responsible = new AuthenticatedUser(15L, "45678901", "ana@mail.com", true,
                List.of(Roles.RESPONSIBLE), 3L);
    }    

    // ------------------------------------------------------------------
    // Casos que deben funcionar
    // ------------------------------------------------------------------
 
    @Test
    @DisplayName("El token tiene 3 partes separadas por puntos (encabezado.contenido.firma)")
    void tokenHasThreeParts() {
        String token = tokenService.createToken(responsible);
 
        assertEquals(3, token.split("\\.").length);
    }

    @Test
    @DisplayName("Crear y verificar un token devuelve el mismo usuario")
    void createAndVerifyReturnsSameUser() {
        String token = tokenService.createToken(responsible);
 
        AuthenticatedUser user = tokenService.verify(token);
 
        assertEquals(15L, user.getId());
        assertEquals("ana@mail.com", user.getEmail());
        assertEquals("45678901", user.getNationalId());
        assertEquals(List.of(Roles.RESPONSIBLE), user.getRoles());
        assertEquals(3L, user.getCompanyId());
        assertTrue(user.hasRole(Roles.RESPONSIBLE));
    }
    
    @Test
    @DisplayName("Un usuario con varios roles los conserva todos")
    void multipleRolesArePreserved() {
        AuthenticatedUser admin = new AuthenticatedUser(1L, "11111111", "admin@mail.com", true,
                List.of(Roles.ADMINISTRATOR, Roles.OFFICIAL), null);
 
        AuthenticatedUser user = tokenService.verify(tokenService.createToken(admin));
 
        assertEquals(List.of(Roles.ADMINISTRATOR, Roles.OFFICIAL), user.getRoles());
    }

    @Test
    @DisplayName("Un usuario sin empresa queda con companyId null")
    void userWithoutCompany() {
        AuthenticatedUser noCompany = new AuthenticatedUser(20L, "22222222", "sin@mail.com", true,
                List.of(), null);
 
        AuthenticatedUser user = tokenService.verify(tokenService.createToken(noCompany));
 
        assertNull(user.getCompanyId());
        assertTrue(user.getRoles().isEmpty());
    }
    
    @Test
    @DisplayName("La duracion del token es 12 horas (43200 segundos)")
    void ttlIsTwelveHours() {
        assertEquals(43200, tokenService.getTtlSeconds());
    }

    @Test
    @DisplayName("Dos logins generan tokens distintos para usuarios distintos")
    void differentUsersGetDifferentTokens() {
        AuthenticatedUser other = new AuthenticatedUser(16L, "99999999", "pedro@mail.com", true,
                List.of(Roles.DRIVER), 3L);
 
        assertNotEquals(tokenService.createToken(responsible), tokenService.createToken(other));
    }

    // ------------------------------------------------------------------
    // Casos que deben ser RECHAZADOS (en el servidor real -> 401)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Rechaza un token modificado (alguien se cambio el rol a ADMINISTRATOR)")
    void rejectsTamperedToken() {
        String token = tokenService.createToken(responsible);
        String[] parts = token.split("\\.");
        
        // Decodificar el contenido, cambiar el rol y volver a codificarlo, dejando la firma original
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        String tamperedPayload = payload.replace(Roles.RESPONSIBLE, Roles.ADMINISTRATOR);
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(tamperedPayload.getBytes(StandardCharsets.UTF_8));
        String tamperedToken = parts[0] + "." + encoded + "." + parts[2];
 
        assertThrows(InvalidTokenException.class, () -> tokenService.verify(tamperedToken));
    
    }

    @Test
    @DisplayName("Rechaza un token firmado con otra clave")
    void rejectsTokenSignedWithOtherSecret() {
        TokenService otherServer = new TokenService(OTHER_SECRET, Duration.ofHours(12));
        String foreignToken = otherServer.createToken(responsible);
 
        assertThrows(InvalidTokenException.class, () -> tokenService.verify(foreignToken));
    }

    @Test
    @DisplayName("Rechaza un token vencido")
    void rejectsExpiredToken() {
        // Duracion negativa: el token ya nace vencido (asi no hay que esperar 12 horas)
        TokenService expiredTokens = new TokenService(SECRET, Duration.ofSeconds(-60));
        String expiredToken = expiredTokens.createToken(responsible);
 
        assertThrows(InvalidTokenException.class, () -> tokenService.verify(expiredToken));
    }

    @Test
    @DisplayName("Rechaza un token de otro emisor aunque tenga la misma clave")
    void rejectsTokenFromOtherIssuer() {
        String otherIssuerToken = JWT.create()
                .withIssuer("otro-sistema")
                .withSubject("15")
                .sign(Algorithm.HMAC256(SECRET));
 
        assertThrows(InvalidTokenException.class, () -> tokenService.verify(otherIssuerToken));
    }

    @Test
    @DisplayName("Rechaza texto que no es un token")
    void rejectsGarbage() {
        assertThrows(InvalidTokenException.class, () -> tokenService.verify("esto.no.es-un-token"));
        assertThrows(InvalidTokenException.class, () -> tokenService.verify("abc"));
        assertThrows(InvalidTokenException.class, () -> tokenService.verify(""));
    }

    // ------------------------------------------------------------------
    // Casos de configuracion de la clave
    // ------------------------------------------------------------------

    @Test
    @DisplayName("No arranca si falta la clave JWT_SECRET")
    void failsWithoutSecret() {
        assertThrows(IllegalStateException.class, () -> new TokenService(null, Duration.ofHours(12)));
    }
 
    @Test
    @DisplayName("No arranca si la clave tiene menos de 32 caracteres")
    void failsWithShortSecret() {
        assertThrows(IllegalStateException.class, () -> new TokenService("corta", Duration.ofHours(12)));
    }
}