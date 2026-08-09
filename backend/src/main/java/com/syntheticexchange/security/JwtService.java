package com.syntheticexchange.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private static final String ISSUER = "synthetic-fhir-exchange";
    private static final int MINIMUM_SECRET_BYTES = 32;

    private final SecretKey signingKey;
    private final Duration tokenTtl;

    public JwtService(
            @Value("${app.security.jwt-secret}") String configuredSecret,
            @Value("${app.security.jwt-ttl:PT1H}") Duration tokenTtl
    ) {
        byte[] secretBytes = decodeSecret(configuredSecret);
        if (secretBytes.length < MINIMUM_SECRET_BYTES) {
            throw new IllegalStateException("JWT secret must contain at least 32 bytes");
        }
        if (tokenTtl == null || tokenTtl.isZero() || tokenTtl.isNegative()) {
            throw new IllegalStateException("JWT TTL must be positive");
        }

        this.signingKey = Keys.hmacShaKeyFor(secretBytes);
        this.tokenTtl = tokenTtl;
    }

    public String issueToken(UserPrincipal principal) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(tokenTtl);

        // Authorization attributes are deliberately not copied into the token.
        // Each request reloads the current role, organization, patient, and
        // enabled state from the database before authorizing an operation.
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(principal.id())
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private static byte[] decodeSecret(String configuredSecret) {
        if (configuredSecret == null || configuredSecret.isBlank()) {
            throw new IllegalStateException("JWT secret must be configured");
        }

        String value = configuredSecret.strip();
        if (value.startsWith("base64:")) {
            try {
                return Base64.getDecoder().decode(value.substring("base64:".length()));
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("JWT secret has invalid Base64 encoding");
            }
        }
        return value.getBytes(StandardCharsets.UTF_8);
    }
}
