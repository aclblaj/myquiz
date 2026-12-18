package com.unitbv.myquiz.thy.controller;

import com.unitbv.myquiz.api.dto.CourseDto;
import com.unitbv.myquiz.api.dto.CourseUpsertDto;
import com.unitbv.myquiz.api.dto.QuestionBankDto;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ThyEditorFailureRetentionTest {
    private final BusinessApiClient api = mock(BusinessApiClient.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var session = mock(SessionService.class);
        when(session.getAuthorizationHeader()).thenReturn(new HttpEntity<Void>(new HttpHeaders()));
        when(session.createAuthorizedRequest(any())).thenAnswer(call -> new HttpEntity<Object>((Object) call.getArgument(0)));
        var translator = new ApiErrorTranslator(new ObjectMapper());
        var courses = new ThyCourseController(api, session, translator);
        var banks = new ThyQuestionBankController(api, session, translator);
        ReflectionTestUtils.setField(courses, "apiBaseUrl", "http://business/api");
        ReflectionTestUtils.setField(banks, "apiBaseUrl", "http://business/api");
        when(api.exchange(anyString(), eq(HttpMethod.GET), any(), eq(CourseDto[].class)))
                .thenReturn(ResponseEntity.ok(new CourseDto[]{new CourseDto(7L, "BDD")}));
        mvc = MockMvcBuilders.standaloneSetup(courses, banks).build();
    }

    @Test
    void newCourseSurvivesApiFailure() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(CourseDto.class))).thenThrow(new ResourceAccessException("synthetic failure"));
        var result = mvc.perform(post("/courses").param("course", "BDD").param("description", "Unsaved description"))
                .andExpect(status().isOk()).andExpect(view().name("courses/course-edit")).andReturn();
        var kept = (CourseUpsertDto) result.getModelAndView().getModel().get("course");
        assertEquals("Unsaved description", kept.getDescription());
    }

    @Test
    void editedCourseRetainsItsPathIdAndListContext() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.PUT), any(), eq(Void.class))).thenThrow(new ResourceAccessException("synthetic failure"));
        mvc.perform(post("/courses/edit/7").param("course", "BDD").param("selectedYear", "2026-2027").param("page", "3").param("pageSize", "20"))
                .andExpect(status().isOk()).andExpect(view().name("courses/course-edit"))
                .andExpect(model().attribute("courseId", 7L)).andExpect(model().attribute("selectedYear", "2026-2027"))
                .andExpect(model().attribute("currentPage", 3));
    }

    @Test
    void questionBankSaveRetainsEnteredNameAndSelectedCourse() throws Exception {
        when(api.exchange(anyString(), eq(HttpMethod.POST), any(), eq(QuestionBankDto.class))).thenThrow(new ResourceAccessException("synthetic failure"));
        var result = mvc.perform(post("/question-banks/save").param("name", "Unsaved bank").param("course", "BDD"))
                .andExpect(status().isOk()).andExpect(view().name("question-banks/question-bank-editor")).andReturn();
        var kept = (QuestionBankDto) result.getModelAndView().getModel().get("questionBank");
        assertEquals("Unsaved bank", kept.getName()); assertEquals("BDD", kept.getCourse());
    }
}
