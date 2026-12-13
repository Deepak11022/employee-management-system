package com.ems.auth.service;

import com.ems.auth.entity.RefreshToken;
import com.ems.auth.entity.User;
import com.ems.auth.repository.RefreshTokenRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.UnauthorizedException;
import com.ems.common.util.TokenHasher;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.security.CurrentUserService;
import com.ems.security.JwtService;
import com.ems.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock RefreshTokenRepository refreshTokenRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock CurrentUserService currentUserService;
    @Mock AuditService auditService;

    PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);   // fast cost for tests
    JwtService jwtService = new JwtService("test-only-secret-key-that-is-at-least-32-bytes-long!", 15, "ems-test");
    AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, refreshTokenRepository, employeeRepository, passwordEncoder,
                jwtService, currentUserService, auditService, 7);
    }

    private User enabledUser(String passwordPlain) {
        User u = new User();
        // id not settable; not needed
        u.setEmail("admin@example.com");
        u.setPasswordHash(passwordEncoder.encode(passwordPlain));
        u.setRole(Role.ADMIN);
        u.setEnabled(true);
        return u;
    }

    @Test
    void login_success_returns_tokens_and_bcrypt_verified() {
        User user = enabledUser("correct-horse");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));

        var res = service.login("ADMIN@example.com", "correct-horse");   // email normalization + case-insensitive
        assertThat(res.accessToken()).isNotBlank();
        assertThat(res.refreshToken()).isNotBlank();
        assertThat(res.tokenType()).isEqualTo("Bearer");
        assertThat(res.user().role()).isEqualTo(Role.ADMIN);
        // stored hash is BCrypt, not plaintext
        assertThat(user.getPasswordHash()).startsWith("$2");
        assertThat(user.getPasswordHash()).isNotEqualTo("correct-horse");
    }

    @Test
    void login_rejects_wrong_password() {
        User user = enabledUser("correct-horse");
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> service.login("admin@example.com", "wrong"))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void login_rejects_unknown_user_without_revealing() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.login("nobody@example.com", "x"))
                .isInstanceOf(UnauthorizedException.class).hasMessage("Invalid email or password");
    }

    @Test
    void login_rejects_disabled_account() {
        User user = enabledUser("pw");
        user.setEnabled(false);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(user));
        assertThatThrownBy(() -> service.login("admin@example.com", "pw")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_rejects_unknown_token() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.refresh("nope")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_rejects_expired_and_revoked() {
        RefreshToken expired = new RefreshToken();
        expired.setExpiresAt(Instant.now().minusSeconds(60));
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("t1"))).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.refresh("t1")).isInstanceOf(UnauthorizedException.class);

        RefreshToken revoked = new RefreshToken();
        revoked.setExpiresAt(Instant.now().plusSeconds(600));
        revoked.setRevoked(true);
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("t2"))).thenReturn(Optional.of(revoked));
        assertThatThrownBy(() -> service.refresh("t2")).isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void refresh_rotates_revokes_old_and_issues_new() {
        User user = enabledUser("pw");
        RefreshToken stored = new RefreshToken();
        stored.setUserId(1L);
        stored.setExpiresAt(Instant.now().plusSeconds(600));
        stored.setRevoked(false);
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("good"))).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        var res = service.refresh("good");
        assertThat(stored.isRevoked()).isTrue();      // old token revoked
        assertThat(res.refreshToken()).isNotBlank();  // new token issued
        assertThat(res.refreshToken()).isNotEqualTo("good");
    }

    @Test
    void logout_revokes_token() {
        RefreshToken stored = new RefreshToken();
        stored.setExpiresAt(Instant.now().plusSeconds(600));
        when(refreshTokenRepository.findByTokenHash(TokenHasher.sha256Hex("good"))).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> inv.getArgument(0));
        service.logout("good", 1L);
        assertThat(stored.isRevoked()).isTrue();
    }

    @Test
    void logout_is_idempotent_for_unknown_token() {
        when(refreshTokenRepository.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThatCode(() -> service.logout("nope", 1L)).doesNotThrowAnyException();
    }
}
