package com.unitbv.myquiz.auth.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityErrorHandlingTest {
    private final ProblemDetailFactory factory = factory();

    @Test
    void writesProblemDetailForUnauthenticatedApiRequest() throws Exception {
        MockHttpServletRequest request = request("/api/admin/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ApiAuthenticationEntryPoint(new ObjectMapper(), factory)
                .commence(request, response, new BadCredentialsException("internal auth detail"));

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
        String body = response.getContentAsString();
        assertTrue(body.contains(ApiErrorCode.AUTHENTICATION_REQUIRED.name()));
        assertTrue(!body.contains("internal auth detail"));
    }

    @Test
    void writesProblemDetailForForbiddenApiRequest() throws Exception {
        MockHttpServletRequest request = request("/api/admin/roles");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new ApiAccessDeniedHandler(new ObjectMapper(), factory)
                .handle(request, response, new AccessDeniedException("internal permission detail"));

        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
        String body = response.getContentAsString();
        assertTrue(body.contains(ApiErrorCode.ACCESS_DENIED.name()));
        assertTrue(!body.contains("internal permission detail"));
    }

    @Test
    void mapsIamFailureToServiceUnavailable() {
        var response = new GlobalApiExceptionHandler(factory()).handleApiException(
                new DependencyUnavailableException("IAM connection refused", new IllegalStateException("secret")),
                request("/api/auth/check-permission"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        var problem = response.getBody();
        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE.name(), problem.getProperties().get("code"));
        assertTrue(!problem.getDetail().contains("secret"));
    }

    private static ProblemDetailFactory factory() {
        StaticMessageSource messages = new StaticMessageSource();
        for (ApiErrorCode code : ApiErrorCode.values()) {
            messages.addMessage(code.titleKey(), Locale.ENGLISH, code.name());
            messages.addMessage(code.detailKey(), Locale.ENGLISH, "Public detail for " + code.name());
        }
        return new ProblemDetailFactory(new PublicErrorCatalog(messages));
    }

    private static MockHttpServletRequest request(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI(uri);
        request.addPreferredLocale(Locale.ENGLISH);
        return request;
    }
}
