package com.unitbv.myquiz.iam.config;

import org.junit.jupiter.api.Test;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminUserInitializerTest {

    @Test
    void localDockerProfileCreatesAdminWithBcryptHashedInitialPassword() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        CacheManager cacheManager = mock(CacheManager.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("admin"))).thenReturn(0);

        new AdminUserInitializer(jdbcTemplate, cacheManager, "admin", "docker").run();

        verify(jdbcTemplate).update(anyString(), eq("admin"), eq("admin@myquiz.local"),
                org.mockito.ArgumentMatchers.argThat(hash -> hash instanceof String
                        && new BCryptPasswordEncoder().matches("admin", (String) hash)));
    }

    @Test
    void nonDockerProfileRejectsInitialShortPassword() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("admin"))).thenReturn(0);

        new AdminUserInitializer(jdbcTemplate, mock(CacheManager.class), "admin", "").run();

        verify(jdbcTemplate, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void nonDockerProfileAcceptsExternallyConfiguredStrongPassword() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("admin"))).thenReturn(0);
        String password = "test-bootstrap-password-2026";

        new AdminUserInitializer(jdbcTemplate, mock(CacheManager.class), password, "").run();

        verify(jdbcTemplate).update(anyString(), eq("admin"), eq("admin@myquiz.local"),
                org.mockito.ArgumentMatchers.argThat(hash -> hash instanceof String
                        && new BCryptPasswordEncoder().matches(password, (String) hash)));
    }
}
