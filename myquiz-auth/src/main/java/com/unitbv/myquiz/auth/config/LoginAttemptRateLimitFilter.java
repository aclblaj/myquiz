package com.unitbv.myquiz.auth.config;

import com.unitbv.myquiz.auth.exception.ProblemDetailFactory;
import com.unitbv.myquiz.auth.exception.RequestCorrelationFilter;
import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class LoginAttemptRateLimitFilter extends OncePerRequestFilter {
    private static final String LOGIN_PATH = "/api/auth/login";
    private final LoginAttemptRateLimiter rateLimiter;
    private final ProblemDetailFactory problemDetailFactory;
    private final ObjectMapper objectMapper;

    public LoginAttemptRateLimitFilter(LoginAttemptRateLimiter rateLimiter,
                                       ProblemDetailFactory problemDetailFactory,
                                       ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.problemDetailFactory = problemDetailFactory;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return !"POST".equalsIgnoreCase(request.getMethod()) || !LOGIN_PATH.equals(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        int retryAfter = rateLimiter.acquire(request.getRemoteAddr());
        if (retryAfter == 0) {
            chain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Integer.toString(retryAfter));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problemDetailFactory.create(
                ApiErrorCode.TOO_MANY_REQUESTS, request, MDC.get(RequestCorrelationFilter.MDC_KEY)));
    }
}
