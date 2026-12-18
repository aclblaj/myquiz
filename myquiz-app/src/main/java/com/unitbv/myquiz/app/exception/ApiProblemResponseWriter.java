package com.unitbv.myquiz.app.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Writes the shared RFC 9457 response format for Spring Security failures. */
@Component
public class ApiProblemResponseWriter {
    private final ObjectMapper objectMapper;
    private final ProblemDetailFactory problemDetailFactory;

    public ApiProblemResponseWriter(ObjectMapper objectMapper, ProblemDetailFactory problemDetailFactory) {
        this.objectMapper = objectMapper;
        this.problemDetailFactory = problemDetailFactory;
    }

    public boolean isApiRequest(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (path == null) {
            return false;
        }
        String applicationPath = contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)
                ? path.substring(contextPath.length())
                : path;
        return applicationPath.startsWith("/api/") || "/api".equals(applicationPath);
    }

    public void write(ApiErrorCode code, HttpServletRequest request, HttpServletResponse response) throws IOException {
        ProblemDetail problem = problemDetailFactory.create(
                code, request, MDC.get(RequestCorrelationFilter.MDC_KEY));
        response.setStatus(problem.getStatus());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), problem);
    }
}
