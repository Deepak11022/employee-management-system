package com.ems.auth.service;

import com.ems.auth.dto.AuthResponse;
import com.ems.auth.dto.UserDto;
import com.ems.auth.entity.RefreshToken;
import com.ems.auth.entity.User;
import com.ems.auth.repository.RefreshTokenRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.UnauthorizedException;
import com.ems.common.util.TokenHasher;
import com.ems.employee.entity.Employee;
import com.ems.employee.repository.EmployeeRepository;
import com.ems.security.CustomUserDetails;
import com.ems.security.CurrentUserService;
import com.ems.security.JwtService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final EmployeeRepository employeeRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final CurrentUserService currentUserService;
    private final AuditService auditService;
    private final long refreshTokenExpirationDays;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       EmployeeRepository employeeRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       CurrentUserService currentUserService,
                       AuditService auditService,
                       @Value("${ems.jwt.refresh-token-expiration-days:7}") long refreshTokenExpirationDays) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.employeeRepository = employeeRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.currentUserService = currentUserService;
        this.auditService = auditService;
        this.refreshTokenExpirationDays = refreshTokenExpirationDays;
    }

    @Transactional
    public AuthResponse login(String email, String rawPassword) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));

        if (!user.isEnabled()) {
            audit(user.getId(), "LOGIN_FAILED_DISABLED", user.getId());
            throw new UnauthorizedException("Account is disabled");
        }
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            audit(user.getId(), "LOGIN_FAILED", user.getId());
            throw new UnauthorizedException("Invalid email or password");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);
        audit(user.getId(), "LOGIN_SUCCESS", user.getId());
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new UnauthorizedException("Refresh token is required");
        }
        String tokenHash = TokenHasher.sha256Hex(rawRefreshToken.trim());
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (stored.isRevoked() || stored.isExpired()) {
            throw new UnauthorizedException("Refresh token expired or revoked");
        }
        // Rotation: revoke the presented token and issue a fresh pair
        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        User user = userRepository.findById(stored.getUserId())
                .orElseThrow(() -> new UnauthorizedException("User no longer exists"));
        if (!user.isEnabled()) {
            throw new UnauthorizedException("Account is disabled");
        }
        audit(user.getId(), "TOKEN_REFRESH", user.getId());
        return issueTokens(user);
    }

    @Transactional
    public void logout(String rawRefreshToken, Long actorUserId) {
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String tokenHash = TokenHasher.sha256Hex(rawRefreshToken.trim());
            refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
            });
        }
        if (actorUserId != null) {
            audit(actorUserId, "LOGOUT", actorUserId);
        }
    }

    @Transactional(readOnly = true)
    public UserDto me() {
        CustomUserDetails principal = currentUserService.currentUser();
        return toUserDto(principal.getId());
    }

    public UserDto toUserDto(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UnauthorizedException("User no longer exists"));
        return toUserDto(user);
    }

    public UserDto toUserDto(User user) {
        Long userId = user.getId();
        Employee employee = userId == null ? null : employeeRepository.findByUserId(userId).orElse(null);
        return new UserDto(
                userId,
                user.getEmail(),
                user.getRole(),
                user.isEnabled(),
                employee == null ? null : employee.getId(),
                employee == null ? null : employee.getEmployeeCode(),
                employee == null ? user.getFirstName() : employee.getFirstName(),
                employee == null ? user.getLastName() : employee.getLastName(),
                employee == null ? null : employee.getProfileImage(),
                user.getCreatedAt()
        );
    }

    private AuthResponse issueTokens(User user) {
        CustomUserDetails principal = new CustomUserDetails(
                user.getId(), user.getEmail(), user.getPasswordHash(), user.getRole(), user.isEnabled());
        String accessToken = jwtService.generateAccessToken(principal);
        String rawRefreshToken = TokenHasher.generateOpaqueToken();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setTokenHash(TokenHasher.sha256Hex(rawRefreshToken));
        refreshToken.setUserId(user.getId());
        refreshToken.setExpiresAt(Instant.now().plus(refreshTokenExpirationDays, ChronoUnit.DAYS));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return AuthResponse.of(accessToken, rawRefreshToken, jwtService.getAccessTokenExpirationSeconds(),
                toUserDto(user));
    }

    private void audit(Long actorUserId, String action, Long entityId) {
        try {
            auditService.record(actorUserId, action, "AUTH", entityId, null);
        } catch (RuntimeException ignored) {
            // auditing must never break authentication
        }
    }
}
