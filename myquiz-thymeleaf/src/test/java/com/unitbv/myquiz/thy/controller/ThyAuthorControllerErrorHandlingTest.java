package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.View;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyAuthorControllerErrorHandlingTest {

    @Mock
    private BusinessApiClient businessApiClient;

    @Mock
    private SessionService sessionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        ThyAuthorController controller = new ThyAuthorController(
                businessApiClient, sessionService, new ApiErrorTranslator(new ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8080/api");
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
    void createMapsNetworkFailureToSafeMessage() throws Exception {
        when(sessionService.createAuthorizedRequest(any())).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(businessApiClient.postForEntity(anyString(), any(), any(Class.class)))
                .thenThrow(new ResourceAccessException("jdbc password=secret"));

        mockMvc.perform(post("/authors")
                        .param("name", "Ada Lovelace")
                        .param("initials", "AL"))
                .andExpect(view().name(ControllerSettings.VIEW_AUTHOR_EDIT))
                .andExpect(model().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        "A required service is temporarily unavailable. Please try again later."));
    }

    @Test
    void detailsMapsNotFoundCodeWithoutExposingRemoteDetail() throws Exception {
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<>(new HttpHeaders()));
        HttpClientErrorException failure = HttpClientErrorException.create(
                HttpStatus.NOT_FOUND,
                "Not Found",
                null,
                "{\"code\":\"AUTHOR_NOT_FOUND\",\"detail\":\"database schema and host\"}"
                        .getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        when(businessApiClient.exchange(anyString(), any(), any(), any(Class.class))).thenThrow(failure);

        mockMvc.perform(get("/authors/7/details"))
                .andExpect(view().name(ControllerSettings.VIEW_AUTHOR_DETAILS))
                .andExpect(model().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        "The requested author was not found."));
    }
}
