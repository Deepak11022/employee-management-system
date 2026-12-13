package com.ems.config;

import com.ems.auth.entity.User;
import com.ems.auth.repository.UserRepository;
import com.ems.security.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first ADMIN account on startup if (and only if):
 *   - no ADMIN user exists, and
 *   - EMS_ADMIN_EMAIL + EMS_ADMIN_PASSWORD environment variables are provided.
 * No credentials are hardcoded or committed.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrap(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          @Value("${ems.admin.email:}") String adminEmail,
                          @Value("${ems.admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.countByRole(Role.ADMIN) > 0) {
            return;
        }
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.warn("No ADMIN user exists. Set EMS_ADMIN_EMAIL and EMS_ADMIN_PASSWORD to bootstrap the first admin.");
            return;
        }
        if (adminPassword.length() < 8) {
            log.warn("EMS_ADMIN_PASSWORD must be at least 8 characters; admin bootstrap skipped.");
            return;
        }
        if (userRepository.existsByEmailIgnoreCase(adminEmail.trim())) {
            log.warn("A non-admin user already exists with the configured EMS_ADMIN_EMAIL; admin bootstrap skipped.");
            return;
        }
        User admin = new User();
        admin.setEmail(adminEmail.trim().toLowerCase(java.util.Locale.ROOT));
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(Role.ADMIN);
        admin.setEnabled(true);
        userRepository.save(admin);
        log.info("Bootstrapped initial ADMIN account. Change the password after first login.");
    }
}
