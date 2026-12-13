package com.ems.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey key;
    private final long accessTokenExpirationSeconds;
    private final String issuer;

    public JwtService(
            @Value("${ems.jwt.secret}") String secret,
            @Value("${ems.jwt.access-token-expiration-minutes:15}") long accessTokenExpirationMinutes,
            @Value("${ems.jwt.issuer:ems}") String issuer) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "ems.jwt.secret is not configured. Set the EMS_JWT_SECRET environment variable.");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("ems.jwt.secret must be at least 32 bytes for HS256.");
        }
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenExpirationSeconds = accessTokenExpirationMinutes * 60;
        this.issuer = issuer;
    }

    public String generateAccessToken(CustomUserDetails user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(user.getEmail())
                .issuer(issuer)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(accessTokenExpirationSeconds)))
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .claim("email", user.getEmail())
                .signWith(key)
                .compact();
    }

    /** Build an already-expired token - used by tests; not exposed in production APIs. */
    public String generateExpiredToken(CustomUserDetails user) {
        Instant past = Instant.now().minusSeconds(3600);
        return Jwts.builder()
                .subject(user.getEmail())
                .issuer(issuer)
                .issuedAt(Date.from(past.minusSeconds(600)))
                .expiration(Date.from(past))
                .claim("userId", user.getId())
                .claim("role", user.getRole().name())
                .signWith(key)
                .compact();
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).getSubject();
    }

    public Long extractUserId(String token) {
        Object v = extractAllClaims(token).get("userId");
        if (v instanceof Number n) return n.longValue();
        return v == null ? null : Long.valueOf(v.toString());
    }

    public String extractRole(String token) {
        return extractAllClaims(token).get("role", String.class);
    }

    public boolean isTokenValid(String token, UserDetailsSupplier userDetailsSupplier) {
        try {
            String username = extractUsername(token);
            org.springframework.security.core.userdetails.UserDetails userDetails = userDetailsSupplier.load(username);
            return userDetails != null && userDetails.isEnabled() && !isTokenExpired(token);
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public boolean isTokenValid(String token) {
        try {
            extractAllClaims(token);
            return !isTokenExpired(token);
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    public boolean isTokenExpired(String token) {
        return extractAllClaims(token).getExpiration().before(new Date());
    }

    public long getAccessTokenExpirationSeconds() { return accessTokenExpirationSeconds; }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @FunctionalInterface
    public interface UserDetailsSupplier {
        org.springframework.security.core.userdetails.UserDetails load(String username);
    }
}
