package com.unitbv.myquiz.auth.controller;

import com.unitbv.myquiz.auth.config.JwtUtil;
import com.unitbv.myquiz.auth.exception.DependencyUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

class ManagementControllerErrorHandlingTest {
    @Test
    void userManagementDoesNotTurnIamFailureIntoEmptyUsers() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.getForEntity(eq("http://iam/users"), eq(Object[].class)))
                .thenThrow(new ResourceAccessException("connection refused"));

        var exception = assertThrows(DependencyUnavailableException.class,
                () -> new UserManagementController(restTemplate, "http://iam").getAllUsers());

        assertEquals("DEPENDENCY_UNAVAILABLE", exception.getErrorCode().name());
        verify(restTemplate).getForEntity("http://iam/users", Object[].class);
    }

    @Test
    void roleManagementDoesNotTurnIamFailureIntoEmptyRoles() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.getForEntity(eq("http://iam/roles"), eq(Object[].class)))
                .thenThrow(new ResourceAccessException("connection refused"));

        var exception = assertThrows(DependencyUnavailableException.class,
                () -> new RoleManagementController(restTemplate, "http://iam").getAllRoles());

        assertEquals("DEPENDENCY_UNAVAILABLE", exception.getErrorCode().name());
    }

    @Test
    void permissionManagementDoesNotTurnIamFailureIntoEmptyPermissions() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.getForEntity(eq("http://iam/permissions"), eq(Object[].class)))
                .thenThrow(new ResourceAccessException("connection refused"));

        var exception = assertThrows(DependencyUnavailableException.class,
                () -> new PermissionManagementController(restTemplate, "http://iam").getAllPermissions());

        assertEquals("DEPENDENCY_UNAVAILABLE", exception.getErrorCode().name());
    }

    @Test
    void iamStatisticsDoesNotReturnPartialSuccessWhenIamIsUnavailable() {
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.getForEntity(eq("http://iam/users"), eq(Object[].class)))
                .thenThrow(new ResourceAccessException("connection refused"));
        var controller = new AuthController(restTemplate, mock(JwtUtil.class), mock(PasswordEncoder.class), "http://iam");

        var exception = assertThrows(DependencyUnavailableException.class, controller::getIamStatistics);

        assertEquals("DEPENDENCY_UNAVAILABLE", exception.getErrorCode().name());
    }
}
