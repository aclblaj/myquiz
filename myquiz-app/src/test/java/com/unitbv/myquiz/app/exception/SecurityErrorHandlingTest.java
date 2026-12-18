package com.unitbv.myquiz.app.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class SecurityErrorHandlingTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private ApiAuthenticationEntryPoint authenticationEntryPoint;
    private ApiAccessDeniedHandler accessDeniedHandler;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.authentication-required.title", Locale.ENGLISH, "Authentication required");
        messages.addMessage("error.authentication-required.detail", Locale.ENGLISH, "Authentication is required to access this resource.");
        messages.addMessage("error.access-denied.title", Locale.ENGLISH, "Access denied");
        messages.addMessage("error.access-denied.detail", Locale.ENGLISH, "You do not have permission to perform this operation.");

        ProblemDetailFactory factory = new ProblemDetailFactory(new PublicErrorCatalog(messages));
        ApiProblemResponseWriter responseWriter = new ApiProblemResponseWriter(objectMapper, factory);
        authenticationEntryPoint = new ApiAuthenticationEntryPoint(responseWriter);
        accessDeniedHandler = new ApiAccessDeniedHandler(responseWriter);
    }

    @AfterEach
    void clearTraceId() {
        org.slf4j.MDC.remove(RequestCorrelationFilter.MDC_KEY);
    }

    @Test
    void unauthenticatedApiRequestUsesCentralProblemDetail() throws Exception {
        MockHttpServletRequest request = request("/api/questions");
        MockHttpServletResponse response = new MockHttpServletResponse();
        org.slf4j.MDC.put(RequestCorrelationFilter.MDC_KEY, "security-401-1");

        authenticationEntryPoint.commence(request, response,
                new AuthenticationServiceException("internal authentication detail"));

        var body = objectMapper.readTree(response.getContentAsByteArray());
        assertEquals(401, response.getStatus());
        assertEquals(ApiErrorCode.AUTHENTICATION_REQUIRED.name(), property(body, "code"));
        assertEquals("security-401-1", property(body, "traceId"));
        assertFalse(body.toString().contains("internal authentication detail"));
    }

    @Test
    void forbiddenApiRequestUsesCentralProblemDetail() throws Exception {
        MockHttpServletRequest request = request("/api/admin/users");
        MockHttpServletResponse response = new MockHttpServletResponse();
        org.slf4j.MDC.put(RequestCorrelationFilter.MDC_KEY, "security-403-1");

        accessDeniedHandler.handle(request, response,
                new AccessDeniedException("internal permission detail"));

        var body = objectMapper.readTree(response.getContentAsByteArray());
        assertEquals(403, response.getStatus());
        assertEquals(ApiErrorCode.ACCESS_DENIED.name(), property(body, "code"));
        assertEquals("security-403-1", property(body, "traceId"));
        assertFalse(body.toString().contains("internal permission detail"));
    }

    private MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        request.addPreferredLocale(Locale.ENGLISH);
        return request;
    }

    private String property(JsonNode body, String name) {
        JsonNode direct = body.get(name);
        if (direct != null) {
            return direct.asText();
        }
        return body.path("properties").path(name).asText();
    }
}
