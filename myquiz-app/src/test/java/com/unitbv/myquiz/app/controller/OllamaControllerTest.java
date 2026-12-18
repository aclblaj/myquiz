package com.unitbv.myquiz.app.controller;

import com.unitbv.myquiz.api.dto.OllamaResponseDto;
import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import com.unitbv.myquiz.app.exception.InvalidRequestException;
import com.unitbv.myquiz.app.services.integration.OllamaService;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OllamaControllerTest {

    @Mock
    private OllamaService ollamaService;

    @Test
    void generateContentPropagatesDependencyFailure() {
        DependencyUnavailableException failure = new DependencyUnavailableException(
                "remote status=500", new IllegalStateException("internal dependency detail"));
        when(ollamaService.generateResponse("llama3", "prompt")).thenThrow(failure);

        DependencyUnavailableException thrown = assertThrows(DependencyUnavailableException.class,
                () -> new OllamaController(ollamaService).generateContent(
                        com.unitbv.myquiz.api.dto.OllamaRequestDto.builder()
                                .model("llama3")
                                .prompt("prompt")
                                .build()));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, thrown.getErrorCode());
    }

    @Test
    void generateQuestionsRejectsInvalidInputWithTypedError() {
        InvalidRequestException thrown = assertThrows(InvalidRequestException.class,
                () -> new OllamaController(ollamaService).generateQuestions(" ", 0));

        assertEquals(ApiErrorCode.INVALID_ARGUMENT, thrown.getErrorCode());
    }

    @Test
    void checkStatusKeepsSafeLegacyPayloadWhenDependencyIsUnavailable() {
        when(ollamaService.testConnection()).thenThrow(new IllegalStateException("secret detail"));

        ResponseEntity<String> response = new OllamaController(ollamaService).checkStatus();

        assertEquals(503, response.getStatusCode().value());
        assertEquals("unavailable", response.getBody());
    }
}
