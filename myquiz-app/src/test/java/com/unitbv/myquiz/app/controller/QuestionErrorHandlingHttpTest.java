package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionCorrectionService;
import com.unitbv.myquiz.app.services.question.QuestionService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class QuestionErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private QuestionService questionService;
    @Mock
    private AuthorService authorService;
    @Mock
    private CourseService courseService;
    @Mock
    private QuestionBankService questionBankService;
    @Mock
    private QuestionBankAuthorService questionBankAuthorService;
    @Mock
    private QuestionCorrectionService questionCorrectionService;
    @Mock
    private FilterOptionsService filterOptionsService;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.question-not-found.title", Locale.ENGLISH, "Question not found");
        messages.addMessage("error.question-not-found.detail", Locale.ENGLISH, "The requested question was not found.");
        messages.addMessage("error.invalid-argument.title", Locale.ENGLISH, "Invalid request");
        messages.addMessage("error.invalid-argument.detail", Locale.ENGLISH, "The request contains an invalid value.");
        messages.addMessage("error.validation-failed.title", Locale.ENGLISH, "Validation failed");
        messages.addMessage("error.validation-failed.detail", Locale.ENGLISH, "Request validation failed.");
        messages.addMessage("error.dependency-unavailable.title", Locale.ENGLISH, "Dependency unavailable");
        messages.addMessage("error.dependency-unavailable.detail", Locale.ENGLISH, "A required service is temporarily unavailable.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        QuestionController controller = new QuestionController(
                questionService,
                authorService,
                courseService,
                questionBankService,
                questionBankAuthorService,
                questionCorrectionService,
                filterOptionsService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void missingQuestionUsesCentralProblemDetailContract() throws Exception {
        when(questionService.getQuestionById(42L)).thenReturn(null);

        mockMvc.perform(get("/api/questions/42")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-http-404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "question-http-404"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.QUESTION_NOT_FOUND.name()))
                .andExpect(jsonPath("$.traceId").value("question-http-404"));
    }

    @Test
    void deleteMissingQuestionUsesCentralProblemDetailContract() throws Exception {
        when(questionService.deleteQuestion(42L)).thenReturn(false);

        mockMvc.perform(delete("/api/questions/42")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-delete-404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.QUESTION_NOT_FOUND.name()))
                .andExpect(jsonPath("$.traceId").value("question-delete-404"));
    }

    @Test
    void invalidSampleTypeUsesCentralProblemDetailContract() throws Exception {
        mockMvc.perform(get("/api/questions/sample")
                        .param("type", "not-a-question-type")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-sample-400"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.INVALID_ARGUMENT.name()))
                .andExpect(jsonPath("$.traceId").value("question-sample-400"));
    }

    @Test
    void missingFilterBodyUsesValidationProblemDetail() throws Exception {
        mockMvc.perform(post("/api/questions/filter")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-filter-400"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.VALIDATION_FAILED.name()))
                .andExpect(jsonPath("$.traceId").value("question-filter-400"));
    }

    @Test
    void correctionDependencyFailureUsesCentralProblemDetailContract() throws Exception {
        when(questionCorrectionService.correctGrammar(org.mockito.ArgumentMatchers.any()))
                .thenThrow(new DependencyUnavailableException("internal remote failure", null));

        mockMvc.perform(post("/api/questions/7/correction/grammar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"originalQuestion\":{\"text\":\"Original text\"}}")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-correction-503"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name()))
                .andExpect(jsonPath("$.traceId").value("question-correction-503"));
    }
}
