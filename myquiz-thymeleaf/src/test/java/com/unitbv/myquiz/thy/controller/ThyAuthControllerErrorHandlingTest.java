package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.AuthApiClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.View;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyAuthControllerErrorHandlingTest {

    @Mock
    private AuthApiClient authApiClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ThyAuthController controller = new ThyAuthController(
                authApiClient, new ApiErrorTranslator(new ObjectMapper()));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setViewResolvers((viewName, locale) -> noOpView())
                .build();
    }

    private View noOpView() {
        return (model, request, response) -> {
            // The test asserts the selected view and model; template rendering is out of scope here.
        };
    }

    @Test
    void loginUsesCodeBasedMessageAndDoesNotExposeRemoteDetail() throws Exception {
        HttpClientErrorException failure = HttpClientErrorException.create(
                HttpStatus.UNAUTHORIZED,
                "Unauthorized",
                null,
                "{\"code\":\"AUTHENTICATION_REQUIRED\",\"detail\":\"password hash and database host\"}"
                        .getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        when(authApiClient.post(anyString(), any(), any(Class.class))).thenThrow(failure);

        mockMvc.perform(post("/auth/login")
                        .param("username", "alice")
                        .param("password", "wrong"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_LOGIN))
                .andExpect(model().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        "Invalid username or password."))
                .andExpect(model().attributeDoesNotExist("detail"));
    }

    @Test
    void registerMapsNetworkFailureToSafeMessage() throws Exception {
        when(authApiClient.post(anyString(), any(), any(Class.class)))
                .thenThrow(new ResourceAccessException("database password=secret"));

        mockMvc.perform(post("/auth/register")
                        .param("username", "alice")
                        .param("email", "alice@example.test")
                        .param("password", "secret"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_REGISTER))
                .andExpect(model().attribute(ControllerSettings.ATTR_REGISTER_ERROR_MSG,
                        "A required service is temporarily unavailable. Please try again later."));
    }

    @Test
    void registrationSuccessShowsPendingActivationMessage() throws Exception {
        when(authApiClient.post(anyString(), any(), any(Class.class)))
                .thenReturn(org.springframework.http.ResponseEntity.status(HttpStatus.CREATED)
                        .body(java.util.Map.of("message", "Registration successful. Your account is pending activation by an administrator.")));

        mockMvc.perform(post("/auth/register")
                        .param("username", "alice")
                        .param("email", "alice@example.test")
                        .param("password", "secret-password"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.VIEW_REGISTER))
                .andExpect(model().attribute(ControllerSettings.ATTR_REGISTRATION_SUCCESS, true))
                .andExpect(model().attribute(ControllerSettings.ATTR_REGISTRATION_MESSAGE,
                        "Registration successful. Your account is pending activation by an administrator."));
    }

    @Test
    void logoutRequiresPostAndInvalidatesTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(ControllerSettings.ATTR_JWT_TOKEN, "test-token");

        mockMvc.perform(get("/auth/logout"))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/auth/logout").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.REDIRECT_HOME));

        org.junit.jupiter.api.Assertions.assertTrue(session.isInvalid());
    }

    @Test
    void successfulLoginRotatesSessionIdAndStoresJwtInServerSession() throws Exception {
        when(authApiClient.post(anyString(), any(), any(Class.class)))
                .thenReturn(org.springframework.http.ResponseEntity.ok(Map.of("token", "test-jwt")));
        MockHttpSession session = new MockHttpSession();
        String previousSessionId = session.getId();

        mockMvc.perform(post("/auth/login")
                        .session(session)
                        .param("username", "alice")
                        .param("password", "secret"))
                .andExpect(status().isOk())
                .andExpect(view().name(ControllerSettings.REDIRECT_HOME));

        assertNotEquals(previousSessionId, session.getId());
        assertEquals("test-jwt", session.getAttribute(ControllerSettings.ATTR_JWT_TOKEN));
    }
}
