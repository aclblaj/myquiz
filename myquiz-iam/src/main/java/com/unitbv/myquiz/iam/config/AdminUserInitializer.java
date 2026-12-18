package com.unitbv.myquiz.iam.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class AdminUserInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminUserInitializer.class);
    private static final String ADMIN_USERNAME = "admin";
    private static final String ADMIN_EMAIL = "admin@myquiz.local";
    private static final String ADMIN_ROLE = "ADMINISTRATOR";

    private final JdbcTemplate jdbcTemplate;
    private final CacheManager cacheManager;
    private final String bootstrapPassword;
    private final String activeProfiles;

    public AdminUserInitializer(
            JdbcTemplate jdbcTemplate,
            CacheManager cacheManager,
            @Value("${IAM_BOOTSTRAP_ADMIN_PASSWORD:}") String bootstrapPassword,
            @Value("${spring.profiles.active:}") String activeProfiles) {
        this.jdbcTemplate = jdbcTemplate;
        this.cacheManager = cacheManager;
        this.bootstrapPassword = bootstrapPassword;
        this.activeProfiles = activeProfiles;
    }

    @Override
    public void run(String... args) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, ADMIN_USERNAME);

        if (count == null || count == 0) {
            boolean localDockerProfile = isDockerProfile();
            boolean shortPasswordAllowed = localDockerProfile && "admin".equals(bootstrapPassword);
            if (bootstrapPassword == null || bootstrapPassword.isBlank()
                    || (!shortPasswordAllowed && bootstrapPassword.length() < 12)) {
                log.error("Administrator account is missing. Set IAM_BOOTSTRAP_ADMIN_PASSWORD to at least 12 characters; the local Docker profile also accepts the initial admin/admin credentials.");
                return;
            }

            String passwordHash = new BCryptPasswordEncoder().encode(bootstrapPassword);
            jdbcTemplate.update(
                    "INSERT INTO users (username, email, hashed_password, enabled) VALUES (?, ?, ?, true)",
                    ADMIN_USERNAME,
                    ADMIN_EMAIL,
                    passwordHash);
            log.info("Bootstrap administrator account created from configured credentials");
            evictUsersCache();
        }

        int rolesAssigned = jdbcTemplate.update(
                "INSERT INTO user_roles (user_id, role_id) " +
                        "SELECT u.user_id, r.role_id FROM users u CROSS JOIN roles r " +
                        "WHERE u.username = ? AND r.name = ? ON CONFLICT DO NOTHING",
                ADMIN_USERNAME,
                ADMIN_ROLE);
        if (rolesAssigned > 0) {
            log.info("Administrator role assigned to the bootstrap account");
            evictUsersCache();
        }
    }

    private boolean isDockerProfile() {
        if (activeProfiles == null) {
            return false;
        }
        for (String profile : activeProfiles.split(",")) {
            if ("docker".equals(profile.trim())) {
                return true;
            }
        }
        return false;
    }

    private void evictUsersCache() {
        if (cacheManager == null) {
            return;
        }
        Cache users = cacheManager.getCache("users");
        if (users != null) {
            users.evict(ADMIN_USERNAME);
            users.evict("all");
        }
    }
}
