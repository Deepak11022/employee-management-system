package com.ems.security;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.*;

class JwtServiceTest {

    private static final String SECRET = "test-only-secret-key-that-is-at-least-32-bytes-long!";

    private JwtService service() { return new JwtService(SECRET, 15, "ems-test"); }

    private CustomUserDetails user() {
        return new CustomUserDetails(1L, "admin@example.com", "x", Role.ADMIN, true);
    }

    @Test
    void generated_token_is_valid_and_contains_claims() {
        JwtService jwt = service();
        String token = jwt.generateAccessToken(user());
        assertThat(jwt.isTokenValid(token)).isTrue();
        assertThat(jwt.extractUsername(token)).isEqualTo("admin@example.com");
        assertThat(jwt.extractUserId(token)).isEqualTo(1L);
        assertThat(jwt.extractRole(token)).isEqualTo("ADMIN");
        assertThat(jwt.isTokenExpired(token)).isFalse();
    }

    @Test
    void expired_token_rejected() {
        JwtService jwt = service();
        String expired = jwt.generateExpiredToken(user());
        assertThat(jwt.isTokenValid(expired)).isFalse();
        assertThatThrownBy(() -> jwt.extractUsername(expired)).isInstanceOf(io.jsonwebtoken.JwtException.class);
    }

    @Test
    void tampered_token_rejected() {
        JwtService jwt = service();
        String token = jwt.generateAccessToken(user());
        String tampered = token.substring(0, token.length() - 3) + "abc";
        assertThat(jwt.isTokenValid(tampered)).isFalse();
    }

    @Test
    void token_signed_with_different_secret_rejected() {
        String token = service().generateAccessToken(user());
        JwtService other = new JwtService(SECRET + "x", 15, "ems-test");
        assertThat(other.isTokenValid(token)).isFalse();
    }

    @Test
    void malformed_token_rejected() {
        JwtService jwt = service();
        assertThat(jwt.isTokenValid("not-a-jwt")).isFalse();
        assertThat(jwt.isTokenValid("")).isFalse();
    }

    @Test
    void wrong_issuer_rejected() {
        JwtService jwt = service();
        String token = jwt.generateAccessToken(user());
        JwtService otherIssuer = new JwtService(SECRET, 15, "someone-else");
        assertThat(otherIssuer.isTokenValid(token)).isFalse();
    }

    @Test
    void secret_must_be_configured_and_32_bytes() {
        assertThatThrownBy(() -> new JwtService("", 15, "x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(null, 15, "x")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService("short", 15, "x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void access_token_expiration_seconds() {
        assertThat(service().getAccessTokenExpirationSeconds()).isEqualTo(900);
    }
}
