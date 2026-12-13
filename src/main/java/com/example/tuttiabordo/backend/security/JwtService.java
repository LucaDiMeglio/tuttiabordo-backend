package com.example.tuttiabordo.backend.security;

import com.example.tuttiabordo.backend.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Optional;

/**
 * Servizio crittografico per l'emissione e la verifica dei token JWT (HMAC-SHA256)
 * usati dagli autisti autenticati.
 * <p>
 * Precondizione di avvio: {@code tuttiabordo.jwt.secret} deve essere lungo almeno 32 byte
 * (256 bit), requisito minimo dell'algoritmo HS256; in caso contrario l'applicazione fallisce
 * subito allo startup per impedire l'esecuzione con chiavi deboli.
 */
@Service
public class JwtService {

    public static final String CLAIM_DRIVER_ID = "driverId";
    public static final String CLAIM_ROLE = "role";

    private final SecretKey signingKey;
    private final long expirationMillis;

    public JwtService(AppProperties properties) {
        String secret = properties.getJwt().getSecret();
        // Fail-fast allo startup: HS256 richiede una chiave simmetrica di almeno 256 bit (32 byte)
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("tuttiabordo.jwt.secret deve essere lungo almeno 32 byte");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = properties.getJwt().getExpirationMillis();
    }

    /**
     * Genera un JWT firmato HS256 con claim {@code sub} (username), {@code driverId},
     * {@code role=DRIVER} e scadenza configurabile ({@code tuttiabordo.jwt.expiration-millis}).
     */
    public IssuedToken issueDriverToken(String driverId, String username) {
        long now = System.currentTimeMillis();
        long expiresAt = now + expirationMillis;
        String token = Jwts.builder()
                .subject(username)
                .claim(CLAIM_DRIVER_ID, driverId)
                .claim(CLAIM_ROLE, "DRIVER")
                .issuedAt(new Date(now))
                .expiration(new Date(expiresAt))
                .signWith(signingKey)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Verifica firma crittografica, scadenza e integrità dei claim obbligatori.
     * <p>
     * Restituisce {@link Optional#empty()} invece di propagare eccezioni così che
     * {@link JwtAuthenticationFilter} lasci semplicemente il contesto non autenticato
     * (permettendo comunque il passaggio verso gli endpoint pubblici).
     */
    public Optional<AuthenticatedDriver> parseToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String username = claims.getSubject();
            String driverId = claims.get(CLAIM_DRIVER_ID, String.class);
            String role = claims.get(CLAIM_ROLE, String.class);
            // Accetta esclusivamente token completi e con ruolo esplicito DRIVER
            if (username == null || driverId == null || !"DRIVER".equals(role)) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedDriver(driverId, username, role));
        } catch (JwtException | IllegalArgumentException e) {
            // Firma non valida, token scaduto o payload malformato: trattati uniformemente come non autenticato
            return Optional.empty();
        }
    }

    /** Risultato dell'emissione contenente il token compatto e la sua scadenza in epoch millisecondi. */
    public record IssuedToken(String token, long expiresAtMillis) {
    }

    /** Principal immutabile inserito in {@code SecurityContextHolder} e iniettato nei controller autista. */
    public record AuthenticatedDriver(String driverId, String username, String role) {
    }
}
