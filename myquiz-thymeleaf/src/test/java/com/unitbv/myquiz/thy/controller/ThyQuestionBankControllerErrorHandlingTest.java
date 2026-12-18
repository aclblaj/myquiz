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
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@ExtendWith(MockitoExtension.class)
class ThyQuestionBankControllerErrorHandlingTest {

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private SessionService sessionService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);

        ThyQuestionBankController controller = new ThyQuestionBankController(
                new BusinessApiClient(restTemplate), sessionService, new ApiErrorTranslator(new ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8080/api");
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void createMapsNetworkFailureToSafeMessage() throws Exception {
        when(sessionService.createAuthorizedRequest(any())).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(restTemplate.postForEntity(anyString(), any(), any(Class.class)))
                .thenThrow(new ResourceAccessException("database password=secret"));

        mockMvc.perform(post("/question-banks")
                        .param("name", "Algebra")
                        .param("course", "Mathematics"))
                .andExpect(view().name(ControllerSettings.VIEW_REDIRECT_QUESTION_BANK))
                .andExpect(flash().attribute(ControllerSettings.ATTR_ERROR_MSG,
                        "A required service is temporarily unavailable. Please try again later."));
    }

    @Test
    void notFoundUsesStableCodeMessageAndDoesNotExposeRemoteDetail() throws Exception {
        when(sessionService.getAuthorizationHeader()).thenReturn(new HttpEntity<>(new HttpHeaders()));
        HttpClientErrorException failure = HttpClientErrorException.create(
                HttpStatus.NOT_FOUND,
                "Not Found",
                null,
                "{\"code\":\"QUESTION_BANK_NOT_FOUND\",\"detail\":\"SQL table and host details\"}"
                        .getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);
        when(restTemplate.exchange(anyString(), any(), any(), any(Class.class))).thenThrow(failure);

        mockMvc.perform(get("/question-banks/12"))
                .andExpect(view().name(ControllerSettings.VIEW_REDIRECT_QUESTION_BANK))
                .andExpect(flash().attribute(ControllerSettings.ATTR_ERROR_MSG,
                        "The requested question bank was not found."));
    }
}
