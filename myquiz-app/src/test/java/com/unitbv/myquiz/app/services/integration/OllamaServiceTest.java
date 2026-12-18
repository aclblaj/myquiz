package com.unitbv.myquiz.app.services.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unitbv.myquiz.app.exception.DependencyUnavailableException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OllamaServiceTest {

    @Mock
    private HttpClient httpClient;

    @AfterEach
    void clearInterruptedFlag() {
        Thread.interrupted();
    }

    @Test
    void nonSuccessfulResponseUsesDependencyUnavailableCode() throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(503);
        when(response.body()).thenReturn("remote internal detail");
        when(httpClient.send(any(HttpRequest.class), anyBodyHandler())).thenReturn(response);

        DependencyUnavailableException thrown = assertThrows(DependencyUnavailableException.class,
                () -> configuredService().generateResponse("llama3", "prompt"));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, thrown.getErrorCode());
    }

    @Test
    void ioFailureUsesDependencyUnavailableCode() throws Exception {
        when(httpClient.send(any(HttpRequest.class), anyBodyHandler()))
                .thenThrow(new IOException("remote internal detail"));

        DependencyUnavailableException thrown = assertThrows(DependencyUnavailableException.class,
                () -> configuredService().generateResponse("llama3", "prompt"));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, thrown.getErrorCode());
    }

    @Test
    void interruptedRequestRestoresThreadInterruptFlag() throws Exception {
        when(httpClient.send(any(HttpRequest.class), anyBodyHandler()))
                .thenThrow(new InterruptedException("cancelled"));

        DependencyUnavailableException thrown = assertThrows(DependencyUnavailableException.class,
                () -> configuredService().generateResponse("llama3", "prompt"));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, thrown.getErrorCode());
        assertTrue(Thread.currentThread().isInterrupted());
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse.BodyHandler<String> anyBodyHandler() {
        return (HttpResponse.BodyHandler<String>) any(HttpResponse.BodyHandler.class);
    }

    private OllamaService configuredService() {
        OllamaService service = new OllamaService(new ObjectMapper(), httpClient);
        ReflectionTestUtils.setField(service, "ollamaApiUrl", "http://ollama.test");
        ReflectionTestUtils.setField(service, "defaultModel", "llama3");
        ReflectionTestUtils.setField(service, "timeoutSeconds", 1);
        return service;
    }
}
