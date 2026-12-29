package com.college.exam.config;

import com.college.exam.model.AdminUser;
import com.college.exam.model.Role;
import com.college.exam.repository.AdminUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Securely provisions the initial administrator account from environment variables.
 * Never hardcodes passwords, never overwrites existing accounts, and never seeds student/exam data.
 */
@Component
public class AdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;

    public AdminInitializer(AdminUserRepository adminUserRepository,
                            PasswordEncoder passwordEncoder,
                            AppProperties appProperties) {
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.appProperties = appProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = appProperties.getAdmin().getEmail();
        String initialPassword = appProperties.getAdmin().getInitialPassword();

        if (email == null || email.isBlank()) {
            log.warn("ADMIN_EMAIL is not configured. Skipping initial administrator provisioning.");
            return;
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        try {
            if (adminUserRepository.existsByEmailIgnoreCase(normalizedEmail)) {
                log.info("Administrator account '{}' already exists. No changes made.", normalizedEmail);
                return;
            }

            if (initialPassword == null || initialPassword.isBlank()) {
                log.warn("No administrator account exists for '{}', and ADMIN_INITIAL_PASSWORD is not set. " +
                        "Set ADMIN_INITIAL_PASSWORD in your environment and restart to provision the admin account.",
                        normalizedEmail);
                return;
            }

            if (initialPassword.length() < 8) {
                log.warn("ADMIN_INITIAL_PASSWORD is too short (minimum 8 characters required). " +
                        "Skipping administrator account creation for security.");
                return;
            }

            String hash = passwordEncoder.encode(initialPassword);
            AdminUser admin = new AdminUser(normalizedEmail, hash, Role.ADMIN, true);
            adminUserRepository.save(admin);
            log.info("Initial administrator account '{}' provisioned securely.", normalizedEmail);
        } catch (Exception ex) {
            log.error("Unable to verify or initialize administrator account. Ensure MongoDB is running and reachable.", ex);
        }
    }
}
