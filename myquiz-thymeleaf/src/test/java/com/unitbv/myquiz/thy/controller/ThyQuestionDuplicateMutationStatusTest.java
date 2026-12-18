package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.settings.ControllerSettings;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.QuestionCorrectionService;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class ThyQuestionDuplicateMutationStatusTest {

    @Test
    void selectiveUnlinkMaps401403And404AndKeepsNavigationContext() throws Exception {
        for (HttpStatus status : new HttpStatus[]{HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND}) {
            Fixture fixture = fixture(status, false);
            MvcResult result = fixture.mockMvc.perform(post("/questions/12594/duplicates/remove")
                            .param("duplicateQuestionIds", "12595")
                            .param("courseId", "7").param("questionBankId", "34")
                            .param("authorId", "8").param("type", "MULTICHOICE")
                            .param("page", "2").param("pageSize", "20"))
                    .andReturn();
            assertFailureResult(result, status, "Question not found");
            assertNavigation(result, status);
            assertSessionHandling(fixture.sessionService, status);
        }
    }

    @Test
    void removeAllMaps401403And404AndKeepsNavigationContext() throws Exception {
        for (HttpStatus status : new HttpStatus[]{HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND}) {
            Fixture fixture = fixture(status, false);
            MvcResult result = fixture.mockMvc.perform(post("/questions/12594/duplicates/remove-all")
                            .param("courseId", "7").param("questionBankId", "34")
                            .param("authorId", "8").param("type", "MULTICHOICE")
                            .param("page", "2").param("pageSize", "20"))
                    .andReturn();
            assertFailureResult(result, status, "Question not found");
            assertNavigation(result, status);
            assertSessionHandling(fixture.sessionService, status);
        }
    }

    @Test
    void markResolvedMaps401403And404AndKeepsNavigationContext() throws Exception {
        for (HttpStatus status : new HttpStatus[]{HttpStatus.UNAUTHORIZED, HttpStatus.FORBIDDEN, HttpStatus.NOT_FOUND}) {
            Fixture fixture = fixture(status, true);
            MvcResult result = fixture.mockMvc.perform(post("/duplicates/73/mark-resolved")
                            .param("primaryQuestionId", "12594").param("courseId", "7")
                            .param("questionBankId", "34").param("authorId", "8")
                            .param("type", "MULTICHOICE").param("page", "2").param("pageSize", "20"))
                    .andReturn();
            assertFailureResult(result, status, "The requested resource was not found.");
            assertNavigation(result, status);
            assertSessionHandling(fixture.sessionService, status);
        }
    }

    private Fixture fixture(HttpStatus status, boolean markResolved) {
        SessionService sessionService = mock(SessionService.class);
        RestTemplate restTemplate = mock(RestTemplate.class);
        ApiErrorTranslator translator = new ApiErrorTranslator(new ObjectMapper());
        when(sessionService.validateSessionOrRedirect()).thenReturn(null);
        when(sessionService.createAuthorizedRequest()).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(sessionService.createAuthorizedRequest(any())).thenReturn(new HttpEntity<>(new HttpHeaders()));
        when(restTemplate.exchange(anyString(), eq(markResolved ? HttpMethod.PUT : HttpMethod.POST),
                nullable(HttpEntity.class), eq(Void.class)))
                .thenThrow(remoteError(status, status == HttpStatus.NOT_FOUND
                        ? (markResolved ? "RESOURCE_NOT_FOUND" : "QUESTION_NOT_FOUND")
                        : status == HttpStatus.UNAUTHORIZED ? "AUTHENTICATION_REQUIRED" : "ACCESS_DENIED"));

        MockMvc mockMvc;
        if (markResolved) {
            ThyQuestionDuplicateController controller = new ThyQuestionDuplicateController(
                    new BusinessApiClient(restTemplate), sessionService, translator);
            ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8888/api");
            mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        } else {
            ThyQuestionController controller = new ThyQuestionController(sessionService, new BusinessApiClient(restTemplate),
                    mock(QuestionCorrectionService.class), translator);
            ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://localhost:8888/api");
            mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
        }
        return new Fixture(mockMvc, sessionService);
    }

    private void assertFailureResult(MvcResult result, HttpStatus status, String notFoundMessage) {
        assertEquals(302, result.getResponse().getStatus());
        String redirectedUrl = result.getResponse().getRedirectedUrl();
        assertNotNull(redirectedUrl);
        if (status == HttpStatus.UNAUTHORIZED) {
            assertEquals(ControllerSettings.VIEW_REDIRECT_AUTH_LOGIN.substring("redirect:".length()), redirectedUrl);
        } else {
            assertTrue(redirectedUrl.contains("/questions/12594/duplicates"));
            String expectedMessage = status == HttpStatus.FORBIDDEN
                    ? "You do not have permission to perform this operation."
                    : notFoundMessage;
            assertEquals(expectedMessage, result.getFlashMap().get(ControllerSettings.ATTR_ERROR_MESSAGE));
        }
    }

    private void assertSessionHandling(SessionService sessionService, HttpStatus status) {
        if (status == HttpStatus.UNAUTHORIZED) {
            verify(sessionService).invalidateCurrentSession();
        } else {
            verify(sessionService, never()).invalidateCurrentSession();
        }
    }

    private void assertNavigation(MvcResult result, HttpStatus status) {
        if (status == HttpStatus.UNAUTHORIZED) {
            return;
        }
        assertTrue(result.getResponse().getRedirectedUrl().contains("courseId=7"));
        assertTrue(result.getResponse().getRedirectedUrl().contains("page=2&pageSize=20"));
    }

    private HttpClientErrorException remoteError(HttpStatus status, String code) {
        String payload = "{\"code\":\"" + code + "\"}";
        return HttpClientErrorException.create(status, status.getReasonPhrase(), HttpHeaders.EMPTY,
                payload.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }

    private record Fixture(MockMvc mockMvc, SessionService sessionService) { }
}
