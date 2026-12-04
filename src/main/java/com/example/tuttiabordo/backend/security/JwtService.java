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
 * Generazione e verifica di token JWT firmati HMAC-SHA256 per gli autisti autenticati.
 */
@Service
public class JwtService {

    public static final String CLAIM_DRIVER_ID = "driverId";
    public static final String CLAIM_ROLE = "role";

    private final SecretKey signingKey;
    private final long expirationMillis;

    public JwtService(AppProperties properties) {
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("tuttiabordo.jwt.secret deve essere lungo almeno 32 byte");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = properties.getJwt().getExpirationMillis();
    }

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
            if (username == null || driverId == null || !"DRIVER".equals(role)) {
                return Optional.empty();
            }
            return Optional.of(new AuthenticatedDriver(driverId, username, role));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record IssuedToken(String token, long expiresAtMillis) {
    }

    public record AuthenticatedDriver(String driverId, String username, String role) {
    }
}
