package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import com.unitbv.myquiz.app.exception.GlobalApiExceptionHandler;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.app.services.integration.OllamaService;
import com.unitbv.myquiz.api.dto.OllamaResponseDto;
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
import java.util.List;

import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class OllamaErrorHandlingHttpTest {

    private MockMvc mockMvc;

    @Mock
    private OllamaService ollamaService;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.dependency-unavailable.title", Locale.ENGLISH, "Dependency unavailable");
        messages.addMessage("error.dependency-unavailable.detail", Locale.ENGLISH,
                "A required service is temporarily unavailable.");
        messages.addMessage("error.invalid-argument.title", Locale.ENGLISH, "Invalid request");
        messages.addMessage("error.invalid-argument.detail", Locale.ENGLISH,
                "The request contains an invalid value.");

        GlobalApiExceptionHandler advice = new GlobalApiExceptionHandler(
                new ProblemDetailFactory(new PublicErrorCatalog(messages)));
        mockMvc = MockMvcBuilders.standaloneSetup(new OllamaController(ollamaService))
                .setControllerAdvice(advice)
                .addFilters(new RequestCorrelationFilter())
                .build();
    }

    @Test
    void dependencyFailureUses503ProblemDetailWithoutTechnicalMessage() throws Exception {
        when(ollamaService.generateResponse("llama3", "prompt"))
                .thenThrow(new DependencyUnavailableException(
                        "Ollama API returned error: 500 at http://secret", null));

        mockMvc.perform(post("/api/ollama/generate")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-503-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"llama3\",\"prompt\":\"prompt\",\"stream\":false}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().string(RequestCorrelationFilter.HEADER_NAME, "ollama-503-1"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name()))
                .andExpect(jsonPath("$.detail").value("A required service is temporarily unavailable."))
                .andExpect(jsonPath("$.traceId").value("ollama-503-1"))
                .andExpect(jsonPath("$.detail").value(not(containsString("secret"))));
    }

    @Test
    void invalidTopicUsesCentralInvalidArgumentProblemDetail() throws Exception {
        mockMvc.perform(post("/api/ollama/questions")
                        .param("topic", " ")
                        .param("count", "0")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-input-1"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(ApiErrorCode.INVALID_ARGUMENT.name()))
                .andExpect(jsonPath("$.traceId").value("ollama-input-1"));
    }

    @Test
    void generateContentPreservesSuccessfulResponseContract() throws Exception {
        OllamaResponseDto response = new OllamaResponseDto();
        response.setResponse("generated text");
        response.setModel("llama3");
        response.setDone(true);
        when(ollamaService.generateResponse("llama3", "prompt")).thenReturn(response);

        mockMvc.perform(post("/api/ollama/generate")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-success-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"model\":\"llama3\",\"prompt\":\"prompt\",\"stream\":false}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.response").value("generated text"))
                .andExpect(jsonPath("$.model").value("llama3"))
                .andExpect(jsonPath("$.done").value(true));
    }

    @Test
    void generateQuestionsPreservesSuccessfulResponseContract() throws Exception {
        OllamaResponseDto response = new OllamaResponseDto();
        response.setResponse("question payload");
        response.setDone(true);
        when(ollamaService.generateResponse(null,
                "Generate 3 quiz questions about the following topic: Databases"))
                .thenReturn(response);

        mockMvc.perform(post("/api/ollama/questions")
                        .param("topic", "Databases")
                        .param("count", "3")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-questions-200"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.response").value("question payload"))
                .andExpect(jsonPath("$.done").value(true));
    }

    @Test
    void improveQuestionsReturnsTypedAcknowledgementWithoutClaimingProcessing() throws Exception {
        mockMvc.perform(post("/api/ollama/improve-questions")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-improve-200")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[11,12]"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.message").value("Question improvement request acknowledged; processing is not implemented"))
                .andExpect(jsonPath("$.questionIds[0]").value(11))
                .andExpect(jsonPath("$.questionIds[1]").value(12));
    }

    @Test
    void operationalStatusPreservesHealthContract() throws Exception {
        when(ollamaService.testConnection()).thenReturn(true);

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/ollama/status")
                        .header(RequestCorrelationFilter.HEADER_NAME, "ollama-status-200"))
                .andExpect(status().isOk())
                .andExpect(content().string("operational"));
    }
}
