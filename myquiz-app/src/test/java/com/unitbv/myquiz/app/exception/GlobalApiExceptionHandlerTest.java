package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.app.web.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GlobalApiExceptionHandlerTest {
    private GlobalApiExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.resource-not-found.title", Locale.ENGLISH, "Resource not found");
        messages.addMessage("error.resource-not-found.detail", Locale.ENGLISH, "The requested resource was not found.");
        messages.addMessage("error.internal-error.title", Locale.ENGLISH, "Internal server error");
        messages.addMessage("error.internal-error.detail", Locale.ENGLISH, "An unexpected error occurred. Please try again later.");
        messages.addMessage("error.payload-too-large.title", Locale.ENGLISH, "Payload too large");
        messages.addMessage("error.payload-too-large.detail", Locale.ENGLISH, "The upload exceeds configured limits.");
        handler = new GlobalApiExceptionHandler(new ProblemDetailFactory(new PublicErrorCatalog(messages)));

        request = new MockHttpServletRequest();
        request.setRequestURI("/api/questions/42");
        request.addPreferredLocale(Locale.ENGLISH);
    }

    @Test
    void mapsResourceNotFoundToPublicProblemDetail() {
        ResponseEntity<ProblemDetail> response = handler.handleApiException(
                new ResourceNotFoundException("database id=42"), request);

        assertEquals(404, response.getStatusCode().value());
        assertEquals(MediaType.APPLICATION_PROBLEM_JSON, response.getHeaders().getContentType());
        assertEquals("RESOURCE_NOT_FOUND", response.getBody().getProperties().get("code"));
        assertFalse(response.getBody().getDetail().contains("database id=42"));
    }

    @Test
    void mapsUnexpectedExceptionToGenericProblemDetail() {
        ResponseEntity<ProblemDetail> response = handler.handleUnexpected(
                new IllegalStateException("password=secret"), request);

        assertEquals(500, response.getStatusCode().value());
        assertEquals("INTERNAL_ERROR", response.getBody().getProperties().get("code"));
        assertFalse(response.getBody().getDetail().contains("password=secret"));
    }

    @Test
    void mapsMultipartLimitToPayloadTooLargeProblemDetail() {
        ResponseEntity<ProblemDetail> response = handler.handleUploadTooLarge(
                new MaxUploadSizeExceededException(1024L), request);

        assertEquals(413, response.getStatusCode().value());
        assertEquals("PAYLOAD_TOO_LARGE", response.getBody().getProperties().get("code"));
    }
}
