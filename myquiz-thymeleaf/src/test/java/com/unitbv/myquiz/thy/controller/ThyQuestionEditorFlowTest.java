package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.*;
import com.unitbv.myquiz.api.types.QuestionType;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.QuestionCorrectionService;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ThyQuestionEditorFlowTest {
    private final BusinessApiClient api = mock(BusinessApiClient.class);
    private final SessionService session = mock(SessionService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var controller = new ThyQuestionController(session, api, mock(QuestionCorrectionService.class), new ApiErrorTranslator(new ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://business/api");
        when(session.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new org.springframework.http.HttpHeaders()));
        when(session.createAuthorizedRequest(any())).thenAnswer(call -> new HttpEntity<Object>((Object) call.getArgument(0)));
        when(api.exchange(anyString(), eq(HttpMethod.GET), any(), eq(QuestionBankDto[].class)))
                .thenReturn(ResponseEntity.ok(new QuestionBankDto[0]));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    @Test
    void failedUpdateKeepsContentFractionalWeightsAndNavigation() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class)))
                .thenThrow(new ResourceAccessException("synthetic unavailable service"));
        var result = mvc.perform(post("/questions").param("id", "17").param("questionType", "MULTICHOICE")
                        .param("title", "Keep my title").param("text", "Keep my text").param("response1", "First")
                        .param("weightResponse1", "33.33333").param("weightResponse2", "-50")
                        .param("answerReferenceText", "Keep the reference").param("contextCourseId", "7")
                        .param("page", "3").param("pageSize", "20"))
                .andExpect(status().isOk()).andExpect(view().name("questions/question-editor-mc"))
                .andExpect(model().attribute("selectedCourseId", 7L)).andExpect(model().attribute("currentPage", 3))
                .andReturn();
        QuestionDto kept = (QuestionDto) result.getModelAndView().getModel().get("question");
        assertEquals("Keep my text", kept.getText());
        assertEquals("First", kept.getResponse1());
        assertEquals(33.33333, kept.getWeightResponse1());
        assertEquals(-50.0, kept.getWeightResponse2());
        assertEquals("Keep the reference", kept.getAnswerReferenceText());
        assertNull(kept.getCourse(), "Defaults used for the failed API call must not replace entered fields");
    }

    @Test
    void bindingErrorDoesNotStartAnApiMutation() throws Exception {
        mvc.perform(post("/questions").param("id", "17").param("questionType", "TRUEFALSE")
                        .param("text", "An unsaved statement").param("response1", "Neither"))
                .andExpect(status().isOk()).andExpect(view().name("questions/question-editor-tf"))
                .andExpect(model().attributeHasFieldErrors("question", "response1"));
        verify(api, never()).exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class));
    }

    @Test
    void blankQuestionTextIsRejectedBeforeSaving() throws Exception {
        mvc.perform(post("/questions").param("id", "17").param("questionType", "TRUEFALSE").param("text", " "))
                .andExpect(status().isOk()).andExpect(view().name("questions/question-editor-tf"))
                .andExpect(model().attributeHasFieldErrors("question", "text"));
        verify(api, never()).exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class));
    }

    @Test
    void failedTrueFalseUpdateDerivesWeightsFromSelectedAnswer() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class)))
                .thenThrow(new ResourceAccessException("synthetic failure"));
        var result = mvc.perform(post("/questions").param("id", "17").param("questionType", "TRUEFALSE")
                        .param("text", "A statement").param("response1", "False")
                        .param("weightTrue", "-12.5").param("weightFalse", "75.25"))
                .andExpect(status().isOk()).andExpect(view().name("questions/question-editor-tf")).andReturn();
        QuestionDto kept = (QuestionDto) result.getModelAndView().getModel().get("question");
        assertEquals("False", kept.getResponse1()); assertEquals(0.0, kept.getWeightTrue()); assertEquals(100.0, kept.getWeightFalse());
    }

    @Test
    void failedCreateKeepsANewQuestionWithoutAssigningAnId() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(QuestionDto.class)))
                .thenThrow(new ResourceAccessException("synthetic create failure"));
        var result = mvc.perform(post("/questions").param("questionType", "TRUEFALSE")
                        .param("text", "A new statement").param("response1", "True")
                        .param("weightTrue", "100").param("weightFalse", "-100"))
                .andExpect(status().isOk()).andExpect(view().name("questions/question-editor-tf")).andReturn();
        QuestionDto kept = (QuestionDto) result.getModelAndView().getModel().get("question");
        assertNull(kept.getId()); assertEquals("A new statement", kept.getText());
        assertEquals("True", kept.getResponse1()); assertEquals(100.0, kept.getWeightTrue()); assertEquals(0.0, kept.getWeightFalse());
    }

    @Test
    void successfulSaveKeepsTheReturnContext() throws Exception {
        QuestionDto saved = new QuestionDto(); saved.setId(17L);
        when(api.exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class))).thenReturn(ResponseEntity.ok(saved));
        mvc.perform(post("/questions").param("id", "17").param("questionType", "TRUEFALSE")
                        .param("text", "A statement").param("response1", "True")
                        .param("backUrl", "/questions?mcPage=3&tfPage=2&pageSize=20"))
                .andExpect(status().is3xxRedirection()).andExpect(view().name(org.hamcrest.Matchers.containsString("backUrl=")));
    }

    @Test
    void expiredSessionStillRedirectsToLogin() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.PUT), any(), eq(QuestionDto.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.UNAUTHORIZED));
        mvc.perform(post("/questions").param("id", "17").param("questionType", "TRUEFALSE").param("text", "A statement").param("response1", "False"))
                .andExpect(status().is3xxRedirection()).andExpect(view().name("redirect:/auth/login"));
        verify(session).invalidateCurrentSession();
    }

    @Test
    void unsupportedStoredWeightRequiresAnExplicitSelection() throws Exception {
        QuestionDto stored = new QuestionDto(); stored.setId(17L); stored.setType(QuestionType.MULTICHOICE); stored.setWeightResponse1(17.5);
        when(api.exchange(endsWith("/questions/17"), eq(HttpMethod.GET), any(), eq(QuestionDto.class))).thenReturn(ResponseEntity.ok(stored));
        when(api.exchange(anyString(), eq(HttpMethod.GET), any(), eq(AuthorDto[].class))).thenReturn(ResponseEntity.ok(new AuthorDto[0]));
        var result = mvc.perform(get("/questions/17/edit")).andExpect(status().isOk())
                .andExpect(view().name("questions/question-editor-mc")).andReturn();
        assertEquals(Map.of("weightResponse1", 17.5), result.getModelAndView().getModel().get("storedWeightErrors"));
        QuestionDto display = (QuestionDto) result.getModelAndView().getModel().get("question");
        assertNull(display.getWeightResponse1(), "The editor must require a choice instead of silently using -100");
    }
}
