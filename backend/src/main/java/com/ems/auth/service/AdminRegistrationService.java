package com.ems.auth.service;

import com.ems.auth.dto.RegistrationRequest;
import com.ems.auth.dto.RegistrationResponse;
import com.ems.auth.entity.AdminRegistrationLock;
import com.ems.auth.entity.User;
import com.ems.auth.repository.AdminRegistrationLockRepository;
import com.ems.auth.repository.UserRepository;
import com.ems.common.audit.AuditService;
import com.ems.common.exception.ConflictException;
import com.ems.common.exception.ForbiddenOperationException;
import com.ems.common.exception.RegistrationValidationException;
import com.ems.security.CustomUserDetails;
import com.ems.security.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Secure administrator registration.
 * Initial ADMIN requires no existing ADMIN + one-time server-side setup token + atomic DB lock.
 * Subsequent ADMIN registration requires an authenticated ADMIN. Public callers cannot choose role.
 */
@Service
public class AdminRegistrationService {

    private static final Pattern PHONE_PATTERN = Pattern.compile("^[+0-9()\\-\\s]{6,30}$");

    private final UserRepository userRepository;
    private final AdminRegistrationLockRepository lockRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final String setupToken;

    public AdminRegistrationService(UserRepository userRepository,
                                    AdminRegistrationLockRepository lockRepository,
                                    PasswordEncoder passwordEncoder,
                                    AuditService auditService,
                                    @Value("${ems.admin.registration-setup-token:}") String setupToken) {
        this.userRepository = userRepository;
        this.lockRepository = lockRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.setupToken = setupToken == null ? "" : setupToken;
    }

    @Transactional
    public RegistrationResponse register(RegistrationRequest request, CustomUserDetails actor) {
        validate(request);

        String firstName = request.firstName().trim();
        String lastName = request.lastName().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        String phoneNumber = request.phoneNumber().trim();
        String rawPassword = request.password();       // never trim passwords; never print
        String providedSetupToken = request.setupToken();

        if (userRepository.existsByEmailIgnoreCase(email)) throw new ConflictException("Email already in use");
        boolean hasAdmin = userRepository.countByRole(Role.ADMIN) > 0;
        boolean subsequentAdmin = hasAdmin;

        if (subsequentAdmin) {
            if (actor == null) throw new ConflictException("Registration already completed");   // public initial setup is closed
            if (actor.getRole() != Role.ADMIN || !actor.isEnabled()) {
                throw new ForbiddenOperationException("Only an authenticated ADMIN can create additional administrators");
            }
            // setupToken is only for initial admin setup; do not require it here
        } else {
            if (providedSetupToken == null || providedSetupToken.isBlank()) {
                throw new RegistrationValidationException("Setup token is required");
            }
            if (setupToken.isBlank() || !constantTimeEquals(setupToken, providedSetupToken.trim())) {
                throw new ForbiddenOperationException("Invalid setup token");
            }
            if (!acquireInitialClaim()) throw new ConflictException("Registration already completed");
            // Re-check inside lock/claim after concurrent requests.
            if (userRepository.countByRole(Role.ADMIN) > 0) throw new ConflictException("Registration already completed");
        }

        // Re-check duplicate inside transaction + registration claim.
        if (userRepository.existsByEmailIgnoreCase(email)) throw new ConflictException("Email already in use");

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(Role.ADMIN);       // server-assigned; no client role field; never ADMIN from request
        user.setEnabled(true);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPhoneNumber(phoneNumber);

        User saved = userRepository.save(user);
        userRepository.flush();

        try {
            Long auditActor = subsequentAdmin && actor != null ? actor.getId() : saved.getId();
            auditService.record(auditActor, subsequentAdmin ? "ADMIN_CREATED" : "INITIAL_ADMIN_REGISTERED",
                    "AUTH", saved.getId(), null);
        } catch (RuntimeException ignored) { /* registration must not depend on audit backend availability */ }

        return RegistrationResponse.created(saved);
    }

    private boolean acquireInitialClaim() {
        ensureSingleton();
        try {
            return lockRepository.tryAcquire(AdminRegistrationLock.SINGLETON_ID) == 1;
        } catch (org.springframework.dao.ConcurrencyFailureException e) {
            throw new ConflictException("Registration already completed");   // lock contention; transaction rolled back
        }
    }

    private void ensureSingleton() {
        if (!lockRepository.existsById(AdminRegistrationLock.SINGLETON_ID)) {
            lockRepository.save(new AdminRegistrationLock(AdminRegistrationLock.SINGLETON_ID, false));
            lockRepository.flush();
        }
    }

    private static void validate(RegistrationRequest request) {
        if (request == null) throw new RegistrationValidationException("Registration request is required");
        requireText(request.firstName(), "First name is required");
        requireText(request.lastName(), "Last name is required");
        requireText(request.email(), "Email is required");
        requireText(request.phoneNumber(), "Phone number is required");
        requireText(request.password(), "Password is required");
        requireText(request.confirmPassword(), "Confirm password is required");
        if (request.firstName().length() > 100) throw new RegistrationValidationException("First name too long");
        if (request.lastName().length() > 100) throw new RegistrationValidationException("Last name too long");
        if (request.email().length() > 255) throw new RegistrationValidationException("Email too long");
        if (!request.email().contains("@") || !request.email().contains(".")) {
            throw new RegistrationValidationException("Email must be valid");
        }
        if (!PHONE_PATTERN.matcher(request.phoneNumber().trim()).matches()) {
            throw new RegistrationValidationException("Phone number is invalid");
        }
        if (!PasswordPolicy.isStrong(request.password())) {
            throw new RegistrationValidationException(PasswordPolicy.requirements());
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new RegistrationValidationException("Passwords do not match");
        }
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) throw new RegistrationValidationException(message);
    }

    /** Constant-time secret comparison; value is never logged or returned. */
    private static boolean constantTimeEquals(String expected, String provided) {
        byte[] a = expected == null ? new byte[0] : expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = provided == null ? new byte[0] : provided.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }
}
