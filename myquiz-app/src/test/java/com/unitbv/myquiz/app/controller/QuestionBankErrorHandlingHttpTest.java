package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.services.files.ExportService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
import com.unitbv.myquiz.app.services.question.QuestionErrorService;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class QuestionBankErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private QuestionBankService questionBankService;

    @Mock
    private QuestionErrorService questionErrorService;

    @Mock
    private ExportService exportService;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.question-bank-not-found.title", Locale.ENGLISH, "Question bank not found");
        messages.addMessage("error.question-bank-not-found.detail", Locale.ENGLISH, "The requested question bank was not found.");
        messages.addMessage("error.access-denied.title", Locale.ENGLISH, "Access denied");
        messages.addMessage("error.access-denied.detail", Locale.ENGLISH, "You do not have permission to perform this operation.");
        messages.addMessage("error.internal-error.title", Locale.ENGLISH, "Internal server error");
        messages.addMessage("error.internal-error.detail", Locale.ENGLISH, "The server could not complete the request.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        QuestionBankController controller = new QuestionBankController(
                questionBankService, questionErrorService, exportService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .addPlaceholderValue("FRONTEND_URL", "http://localhost")
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void questionBankNotFoundUsesCentralProblemDetailContract() throws Exception {
        when(questionBankService.getQuestionBankById(42L)).thenThrow(new ResourceNotFoundException(
                ApiErrorCode.QUESTION_BANK_NOT_FOUND, "internal question bank id=42"));

        mockMvc.perform(get("/api/question-banks/42")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-bank-http-42"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "question-bank-http-42"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("QUESTION_BANK_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("The requested question bank was not found."))
                .andExpect(jsonPath("$.traceId").value("question-bank-http-42"));
    }

    @Test
    void xmlExportWithoutPermissionUsesCentralProblemDetailContract() throws Exception {
        mockMvc.perform(get("/api/question-banks/42/export-xml")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-bank-forbidden-1"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").value("question-bank-forbidden-1"));
    }

    @Test
    void csvExportUnexpectedFailureUsesCentralInternalProblemDetail() throws Exception {
        when(questionBankService.getQuestionBankById(42L))
                .thenThrow(new IllegalStateException("database details"));

        mockMvc.perform(get("/api/question-banks/42/export-mc")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-bank-export-1"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("The server could not complete the request."))
                .andExpect(jsonPath("$.traceId").value("question-bank-export-1"));
    }

    @Test
    void csvExportMissingQuestionBankUsesCentralNotFoundProblemDetail() throws Exception {
        when(questionBankService.getQuestionBankById(42L))
                .thenThrow(new ResourceNotFoundException(
                        ApiErrorCode.QUESTION_BANK_NOT_FOUND, "internal question bank id=42"));

        mockMvc.perform(get("/api/question-banks/42/export-mc")
                        .header(RequestCorrelationFilter.HEADER_NAME, "question-bank-export-404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("QUESTION_BANK_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").value("question-bank-export-404"));
    }
}
