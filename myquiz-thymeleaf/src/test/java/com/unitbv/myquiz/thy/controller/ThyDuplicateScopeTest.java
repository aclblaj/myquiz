package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.*;
import com.unitbv.myquiz.thy.exception.ApiErrorTranslator;
import com.unitbv.myquiz.thy.service.BusinessApiClient;
import com.unitbv.myquiz.thy.service.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ThyDuplicateScopeTest {
    private final BusinessApiClient api = mock(BusinessApiClient.class);
    private final SessionService session = mock(SessionService.class);
    private ThyDuplicateManagementController controller;

    @BeforeEach
    void setUp() {
        controller = new ThyDuplicateManagementController(api, session, new ApiErrorTranslator(new ObjectMapper()));
        ReflectionTestUtils.setField(controller, "apiBaseUrl", "http://business/api");
        when(session.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(session.createAuthorizedRequest(any())).thenAnswer(call -> new HttpEntity<Object>((Object) call.getArgument(0)));
        when(api.exchange(anyString(), eq(HttpMethod.GET), any(), eq(CourseDto[].class)))
                .thenReturn(ResponseEntity.ok(new CourseDto[]{new CourseDto(7L, "BDD")}));
        when(api.exchange(anyString(), eq(HttpMethod.GET), any(), eq(DuplicateRecomputeHistoryDto[].class)))
                .thenReturn(ResponseEntity.ok(new DuplicateRecomputeHistoryDto[0]));
        var bank = new QuestionBankSummaryDto(); bank.setId(34L); bank.setName("SQL"); bank.setCourse("BDD");
        var banks = new QuestionBankFilterResponseDto(); banks.setQuestionBanks(List.of(bank)); banks.setTotalPages(1);
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(QuestionBankFilterResponseDto.class)))
                .thenReturn(ResponseEntity.ok(banks));
        var authors = new AuthorFilterResponseDto(); authors.setAuthors(List.of()); authors.setTotalPages(1);
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(AuthorFilterResponseDto.class)))
                .thenReturn(ResponseEntity.ok(authors));
    }

    @Test
    void nativeRefreshLoadsOptionsWithoutStartingRecompute() {
        var model = new ExtendedModelMap();
        assertEquals("questions/duplicate-recompute", controller.recomputeDuplicates(7L, "levenshtein", "loadCascade", 34L, null, 1, 10, model));
        assertEquals("levenshtein", model.get("selectedStrategy"));
        assertEquals(34L, model.get("selectedQuestionBankId"));
        verifyNoRecompute();
    }

    @Test
    void staleBankSelectionNeverBroadensAMutationToTheWholeCourse() {
        var model = new ExtendedModelMap();
        controller.recomputeDuplicates(7L, "string-equality", "recompute", 999L, null, 1, 10, model);
        assertNotNull(model.get("errorMessage"));
        assertNull(model.get("selectedQuestionBankId"));
        verifyNoRecompute();
    }

    @Test
    void missingCourseCannotStartRecompute() {
        var model = new ExtendedModelMap();
        controller.recomputeDuplicates(null, "string-equality", "recompute", null, null, 1, 10, model);
        assertNotNull(model.get("errorMessage"));
        verifyNoRecompute();
    }

    @Test
    void validCourseIsSentOnlyOnExplicitRecompute() {
        var result = new CourseDuplicateRecomputeResultDto();
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(CourseDuplicateRecomputeResultDto.class)))
                .thenReturn(ResponseEntity.ok(result));
        var model = new ExtendedModelMap();
        controller.recomputeDuplicates(7L, "string-equality", "recompute", null, null, 1, 10, model);
        verify(api).exchange(contains("courseId=7"), eq(HttpMethod.POST), any(), eq(CourseDuplicateRecomputeResultDto.class));
        assertSame(result, model.get("recomputeResult"));
    }

    private void verifyNoRecompute() {
        verify(api, never()).exchange(anyString(), eq(HttpMethod.POST), any(), eq(CourseDuplicateRecomputeResultDto.class));
    }
}
