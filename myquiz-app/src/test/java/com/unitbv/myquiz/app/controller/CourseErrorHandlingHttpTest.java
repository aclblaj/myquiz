package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.duplicate.DuplicateDeletionTaskService;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Locale;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class CourseErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private CourseService courseService;

    @Mock
    private ExportService exportService;

    @Mock
    private DuplicateDeletionTaskService duplicateDeletionTaskService;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.course-not-found.title", Locale.ENGLISH, "Course not found");
        messages.addMessage("error.course-not-found.detail", Locale.ENGLISH, "The requested course was not found.");
        messages.addMessage("error.invalid-argument.title", Locale.ENGLISH, "Invalid request");
        messages.addMessage("error.invalid-argument.detail", Locale.ENGLISH, "The request contains an invalid value.");
        messages.addMessage("error.validation-failed.title", Locale.ENGLISH, "Validation failed");
        messages.addMessage("error.validation-failed.detail", Locale.ENGLISH, "Request validation failed.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        CourseController controller = new CourseController(
                courseService, exportService, duplicateDeletionTaskService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void courseNotFoundUsesCentralProblemDetailContract() throws Exception {
        when(courseService.findById(42L)).thenThrow(new ResourceNotFoundException(
                ApiErrorCode.COURSE_NOT_FOUND, "internal course id=42"));

        mockMvc.perform(get("/api/courses/42")
                        .header(RequestCorrelationFilter.HEADER_NAME, "course-http-42"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "course-http-42"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("COURSE_NOT_FOUND"))
                .andExpect(jsonPath("$.title").value("Course not found"))
                .andExpect(jsonPath("$.detail").value("The requested course was not found."))
                .andExpect(jsonPath("$.traceId").value("course-http-42"));
    }

    @Test
    void missingScopeUsesInvalidArgumentProblemDetail() throws Exception {
        mockMvc.perform(get("/api/courses/duplicate-statistics")
                        .header(RequestCorrelationFilter.HEADER_NAME, "course-scope-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.detail").value("The request contains an invalid value."))
                .andExpect(jsonPath("$.traceId").value("course-scope-1"));
    }

    @Test
    void invalidPathParameterUsesValidationProblemDetail() throws Exception {
        mockMvc.perform(get("/api/courses/not-a-number")
                        .header(RequestCorrelationFilter.HEADER_NAME, "course-type-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").value("course-type-1"));
    }

    @Test
    void strategyScopeWithoutIdentifierUsesInvalidArgumentProblemDetail() throws Exception {
        mockMvc.perform(post("/api/courses/recompute-with-strategy")
                        .param("strategy", "levenshtein")
                        .header(RequestCorrelationFilter.HEADER_NAME, "course-strategy-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.traceId").value("course-strategy-1"));
    }
}
