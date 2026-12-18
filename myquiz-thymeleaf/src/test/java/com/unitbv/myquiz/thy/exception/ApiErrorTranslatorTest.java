package com.unitbv.myquiz.thy.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiErrorTranslatorTest {

    private final ApiErrorTranslator translator = new ApiErrorTranslator(new ObjectMapper());

    @Test
    void translatesProblemDetailCodeAndTraceIdWithoutDisplayingRemoteDetail() {
        HttpClientErrorException failure = HttpClientErrorException.create(
                HttpStatus.NOT_FOUND,
                "Not found",
                null,
                "{\"code\":\"AUTHOR_NOT_FOUND\",\"detail\":\"SQL state and stack trace\",\"traceId\":\"req-42\"}".getBytes(StandardCharsets.UTF_8),
                StandardCharsets.UTF_8);

        ApiErrorTranslator.UiError result = translator.translate(failure, "fallback");

        assertEquals(ApiErrorCode.AUTHOR_NOT_FOUND, result.code());
        assertEquals("req-42", result.traceId());
        assertEquals("The requested author was not found.", result.message());
        assertFalse(result.message().contains("SQL state"));
    }

    @Test
    void mapsNetworkFailureToSafeInternalMessage() {
        ApiErrorTranslator.UiError result = translator.translate(
                new IllegalStateException("database password=secret"), "Operation failed.");

        assertEquals(ApiErrorCode.INTERNAL_ERROR, result.code());
        assertEquals("Operation failed.", result.message());
        assertTrue(!result.message().contains("password"));
    }

    @Test
    void mapsStatusWhenRemoteBodyIsNotProblemDetail() {
        ApiErrorTranslator.UiError result = translator.fromStatus(HttpStatus.SERVICE_UNAVAILABLE, "fallback");

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, result.code());
        assertTrue(result.message().contains("temporarily unavailable"));
    }

    @Test
    void mapsCommonApiStatusesToStableSafeCodes() {
        Map<HttpStatus, ApiErrorCode> expectedCodes = Map.of(
                HttpStatus.BAD_REQUEST, ApiErrorCode.VALIDATION_FAILED,
                HttpStatus.UNAUTHORIZED, ApiErrorCode.AUTHENTICATION_REQUIRED,
                HttpStatus.FORBIDDEN, ApiErrorCode.ACCESS_DENIED,
                HttpStatus.NOT_FOUND, ApiErrorCode.RESOURCE_NOT_FOUND,
                HttpStatus.CONFLICT, ApiErrorCode.CONFLICT,
                HttpStatus.PAYLOAD_TOO_LARGE, ApiErrorCode.PAYLOAD_TOO_LARGE,
                HttpStatus.TOO_MANY_REQUESTS, ApiErrorCode.TOO_MANY_REQUESTS,
                HttpStatus.INTERNAL_SERVER_ERROR, ApiErrorCode.INTERNAL_ERROR);

        expectedCodes.forEach((status, expectedCode) -> {
            ApiErrorTranslator.UiError error = translator.fromStatus(status, "Safe fallback");
            assertEquals(expectedCode, error.code(), "status=" + status);
            assertTrue(error.message() != null && !error.message().isBlank(), "status=" + status);
            assertFalse(error.message().contains("remote"), "status=" + status);
        });
    }
}
