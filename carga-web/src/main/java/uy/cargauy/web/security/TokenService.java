package uy.cargauy.web.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.ApplicationScoped;
import uy.cargauy.common.AuthenticatedUser;

@ApplicationScoped
public class TokenService {

    private static final String ISSUER = "carga.uy";
    private static final Duration DEFAULT_TTL = Duration.ofHours(12);
    private static final int MIN_SECRET_LENGTH = 32;

    private Algorithm algorithm;
    private JWTVerifier verifier;
    private Duration ttl;

    public TokenService() {
        // Lo usa WildFly (CDI). La configuracion se hace en init().
    }

    // Lo usan los tests, para no depender de variables de entorno.
    TokenService(String secret, Duration ttl) {
        configure(secret, ttl);
    }

    @PostConstruct
    void init() {
        configure(System.getenv("JWT_SECRET"), DEFAULT_TTL);
    }

    private void configure(String secret, Duration ttl) {
        if (secret == null || secret.length() < MIN_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "Falta la variable de entorno JWT_SECRET (minimo " + MIN_SECRET_LENGTH + " caracteres).");
        }
        this.algorithm = Algorithm.HMAC256(secret);
        this.verifier = JWT.require(algorithm).withIssuer(ISSUER).build();
        this.ttl = ttl;
    }

    public String createToken(AuthenticatedUser user) {
        Instant now = Instant.now();

        JWTCreator.Builder builder = JWT.create()
                .withIssuer(ISSUER)
                .withSubject(String.valueOf(user.getId()))
                .withClaim("email", user.getEmail())
                .withClaim("nationalId", user.getNationalId())
                .withClaim("roles", user.getRoles())
                .withIssuedAt(now)
                .withExpiresAt(now.plus(ttl));

        if (user.getCompanyId() != null) {
            builder.withClaim("companyId", user.getCompanyId());
        }

        return builder.sign(algorithm);
    }

    public AuthenticatedUser verify(String token) {
        try {
            DecodedJWT jwt = verifier.verify(token); // controla firma, emisor y vencimiento
            List<String> roles = jwt.getClaim("roles").asList(String.class);

            return new AuthenticatedUser(
                    Long.valueOf(jwt.getSubject()),
                    jwt.getClaim("nationalId").asString(),
                    jwt.getClaim("email").asString(),
                    true,
                    roles,
                    jwt.getClaim("companyId").asLong()
            );
        } catch (JWTVerificationException | NumberFormatException e) {
            throw new InvalidTokenException("Token invalido o vencido.", e);
        }
    }

    public long getTtlSeconds() {
        return ttl.toSeconds();
    }
}