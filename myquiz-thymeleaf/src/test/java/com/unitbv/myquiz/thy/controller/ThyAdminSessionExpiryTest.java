package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.AdminApiClient;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ThyAdminSessionExpiryTest {

    @Mock
    private SessionService sessionService;
    @Mock
    private AdminApiClient adminApiClient;
    @Mock
    private BusinessApiClient businessApiClient;
    @Mock
    private RedirectAttributes redirectAttributes;

    private ApiErrorTranslator errorTranslator;

    @BeforeEach
    void setUp() {
        errorTranslator = new ApiErrorTranslator(new ObjectMapper());
        lenient().when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        lenient().when(sessionService.hasAdminRole()).thenReturn(true);
        lenient().when(sessionService.hasPermission(anyString())).thenReturn(true);
        lenient().when(sessionService.createAuthorizedRequest()).thenReturn(new HttpEntity<>(new HttpHeaders()));
    }

    @Test
    void roleApi401InvalidatesSessionAndReturnsToLogin() {
        when(adminApiClient.exchange(eq("/roles"), any(), any(), any(ParameterizedTypeReference.class))).thenThrow(unauthorized());
        ThyRoleManagementController controller = new ThyRoleManagementController(
                adminApiClient, sessionService, errorTranslator);

        String result = controller.listRoles(new ExtendedModelMap());

        assertEquals(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN, result);
        verify(sessionService).invalidateCurrentSession();
    }

    @Test
    void permissionApi401InvalidatesSessionAndReturnsToLogin() {
        when(adminApiClient.exchange(eq("/permissions"), any(), any(), any(ParameterizedTypeReference.class))).thenThrow(unauthorized());
        ThyPermissionManagementController controller = new ThyPermissionManagementController(
                adminApiClient, sessionService, errorTranslator);

        String result = controller.listPermissions(new ExtendedModelMap());

        assertEquals(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN, result);
        verify(sessionService).invalidateCurrentSession();
    }

    @Test
    void userApi401InvalidatesSessionAndReturnsToLogin() {
        when(adminApiClient.exchange(eq(ControllerSettings.API_ADMIN_USERS + "/42"), any(), any(), eq(Void.class)))
                .thenThrow(unauthorized());
        ThyUserManagementController controller = new ThyUserManagementController(
                adminApiClient, sessionService, errorTranslator);

        String result = controller.deleteUser(42L);

        assertEquals(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN, result);
        verify(sessionService).invalidateCurrentSession();
    }

    @Test
    void dataApi401InvalidatesSessionAndReturnsToLogin() {
        when(businessApiClient.exchange(anyString(), any(), any(), eq(Void.class))).thenThrow(unauthorized());
        ThyDataManagementController controller = new ThyDataManagementController(
                sessionService, businessApiClient, errorTranslator);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost/api");

        String result = controller.deleteAllData(redirectAttributes);

        assertEquals(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN, result);
        verify(sessionService).invalidateCurrentSession();
        verify(redirectAttributes, never()).addFlashAttribute(eq(ControllerSettings.ATTR_ERROR), any());
    }

    @Test
    void roleApi403KeepsSessionAndReturnsSafeAccessDeniedMessage() {
        when(adminApiClient.exchange(eq("/roles"), any(), any(), any(ParameterizedTypeReference.class))).thenThrow(
                HttpClientErrorException.create(HttpStatus.FORBIDDEN, "Forbidden", null, null, null));
        ThyRoleManagementController controller = new ThyRoleManagementController(
                adminApiClient, sessionService, errorTranslator);
        ExtendedModelMap model = new ExtendedModelMap();

        String result = controller.listRoles(model);

        assertEquals("admin/role-list", result);
        assertEquals("You do not have permission to perform this operation.",
                model.getAttribute(ControllerSettings.ATTR_ERROR));
        verify(sessionService, never()).invalidateCurrentSession();
    }

    private HttpClientErrorException unauthorized() {
        return HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null);
    }
}
