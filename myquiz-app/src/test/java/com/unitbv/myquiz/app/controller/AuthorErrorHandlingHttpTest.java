package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.services.author.AuthorService;
import com.unitbv.myquiz.app.services.course.CourseService;
import com.unitbv.myquiz.app.services.filter.FilterOptionsService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankAuthorService;
import com.unitbv.myquiz.app.services.questionbank.QuestionBankService;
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
class AuthorErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private AuthorService authorService;
    @Mock
    private QuestionBankAuthorService questionBankAuthorService;
    @Mock
    private QuestionBankService questionBankService;
    @Mock
    private CourseService courseService;
    @Mock
    private FilterOptionsService filterOptionsService;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.author-not-found.title", Locale.ENGLISH, "Author not found");
        messages.addMessage("error.author-not-found.detail", Locale.ENGLISH, "The requested author was not found.");
        messages.addMessage("error.invalid-argument.title", Locale.ENGLISH, "Invalid request");
        messages.addMessage("error.invalid-argument.detail", Locale.ENGLISH, "The request contains an invalid value.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        AuthorController controller = new AuthorController(
                authorService,
                questionBankAuthorService,
                questionBankService,
                courseService,
                filterOptionsService);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(advice)
                .addPlaceholderValue("FRONTEND_URL", "http://localhost:3000")
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void missingAuthorUsesCentralProblemDetailContract() throws Exception {
        when(authorService.getAuthorById(42L)).thenReturn(null);

        mockMvc.perform(get("/api/authors/42")
                        .header(RequestCorrelationFilter.HEADER_NAME, "author-http-42"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "author-http-42"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.AUTHOR_NOT_FOUND.name()))
                .andExpect(jsonPath("$.title").value("Author not found"))
                .andExpect(jsonPath("$.detail").value("The requested author was not found."))
                .andExpect(jsonPath("$.traceId").value("author-http-42"));
    }
}
