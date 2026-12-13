package com.ems.auth.controller;

import com.ems.auth.dto.AuthResponse;
import com.ems.auth.dto.LoginRequest;
import com.ems.auth.dto.LogoutRequest;
import com.ems.auth.dto.RefreshRequest;
import com.ems.auth.dto.RegistrationRequest;
import com.ems.auth.dto.RegistrationResponse;
import com.ems.auth.dto.SignupRequest;
import com.ems.auth.dto.SignupResponse;
import com.ems.auth.dto.UserDto;
import com.ems.auth.service.AdminRegistrationService;
import com.ems.auth.service.AuthService;
import com.ems.auth.service.SignupRateLimiter;
import com.ems.auth.service.SignupService;
import com.ems.security.CurrentUserService;
import com.ems.security.CustomUserDetails;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Login, token refresh, logout, current profile")
public class AuthController {

    private final AuthService authService;
    private final SignupService signupService;
    private final SignupRateLimiter signupRateLimiter;
    private final AdminRegistrationService adminRegistrationService;
    private final CurrentUserService currentUserService;

    public AuthController(AuthService authService, SignupService signupService,
                          SignupRateLimiter signupRateLimiter, AdminRegistrationService adminRegistrationService,
                          CurrentUserService currentUserService) {
        this.authService = authService;
        this.signupService = signupService;
        this.signupRateLimiter = signupRateLimiter;
        this.adminRegistrationService = adminRegistrationService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/signup")
    @Operation(summary = "Register an employee account; role is always EMPLOYEE")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request,
                                                 HttpServletRequest httpRequest) {
        String client = httpRequest == null ? "" : httpRequest.getRemoteAddr();
        if (!signupRateLimiter.tryAcquire(client)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .body(new SignupResponse("Too many signup attempts. Please wait a moment and try again."));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(signupService.signup(request));
    }

    @PostMapping("/register")
    @Operation(summary = "Secure initial ADMIN registration or ADMIN-authorized admin creation; role is server-assigned")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegistrationRequest request,
                                                         @AuthenticationPrincipal CustomUserDetails user) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminRegistrationService.register(request, user));
    }

    @PostMapping("/login")
    @Operation(summary = "Login with email + password; returns JWT access + refresh token")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request.email(), request.password()));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token; returns new JWT access + refresh token")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ResponseEntity.ok(authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke refresh token")
    public ResponseEntity<Void> logout(@RequestBody(required = false) LogoutRequest request) {
        Long actorId = null;
        try {
            actorId = currentUserService.currentUserId();
        } catch (RuntimeException ignored) {
            // logout is idempotent; no authenticated context required
        }
        authService.logout(request == null ? null : request.refreshToken(), actorId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @Operation(summary = "Current authenticated user profile")
    public ResponseEntity<UserDto> me() {
        return ResponseEntity.ok(authService.me());
    }
}
