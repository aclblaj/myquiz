package com.unitbv.myquiz.iam.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;

@Component
public class ProblemDetailFactory {
    public static final String TRACE_ID_PROPERTY = "traceId";
    private final PublicErrorCatalog errorCatalog;

    public ProblemDetailFactory(PublicErrorCatalog errorCatalog) {
        this.errorCatalog = errorCatalog;
    }

    public ProblemDetail create(ApiErrorCode code, HttpServletRequest request, String traceId) {
        Locale locale = request.getLocale() == null ? Locale.ENGLISH : request.getLocale();
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.valueOf(code.defaultStatus()));
        problem.setType(URI.create("https://myquiz.example/problems/"
                + code.name().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(errorCatalog.title(code, locale));
        problem.setDetail(errorCatalog.detail(code, locale));
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code.name());
        if (traceId != null && !traceId.isBlank()) {
            problem.setProperty(TRACE_ID_PROPERTY, traceId);
        }
        return problem;
    }

    public void addViolation(ProblemDetail problem, String field, String message) {
        Object existing = problem.getProperties().get("violations");
        @SuppressWarnings("unchecked")
        java.util.List<java.util.Map<String, String>> violations = existing instanceof java.util.List<?> list
                ? (java.util.List<java.util.Map<String, String>>) list
                : new java.util.ArrayList<>();
        violations.add(java.util.Map.of(
                "field", field == null ? "request" : field,
                "message", message == null || message.isBlank() ? "Invalid value." : message));
        problem.setProperty("violations", violations);
    }
}
