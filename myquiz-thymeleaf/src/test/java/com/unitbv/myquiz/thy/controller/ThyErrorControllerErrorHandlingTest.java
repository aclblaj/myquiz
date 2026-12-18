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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyErrorControllerErrorHandlingTest {

    @Mock
    private BusinessApiClient businessApiClient;

    @Mock
    private SessionService sessionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.createAuthorizedRequest()).thenReturn(new HttpEntity<>(new HttpHeaders()));

        ThyErrorController controller = new ThyErrorController(
                businessApiClient, sessionService, new ApiErrorTranslator(new ObjectMapper()));
        org.springframework.test.util.ReflectionTestUtils.setField(
                controller, "apiBaseUrl", "http://localhost:8080/api");
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void resolveDoesNotExposeRemoteDetail() throws Exception {
        HttpClientErrorException failure = HttpClientErrorException.create(
                HttpStatus.NOT_FOUND,
                "Not Found",
                null,
                "{\"code\":\"RESOURCE_NOT_FOUND\",\"detail\":\"database host and SQL details\"}"
                        .getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        when(businessApiClient.exchange(anyString(), any(), any(), eq(Void.class))).thenThrow(failure);

        mockMvc.perform(post("/errors/11/resolve"))
                .andExpect(view().name("redirect:/errors?page=1&pageSize=10"))
                .andExpect(flash().attribute(ControllerSettings.ATTR_ERROR_MESSAGE,
                        "The requested resource was not found."));
    }
}
