package com.unitbv.myquiz.iam.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class InternalServiceKeyFilter extends OncePerRequestFilter {
    private static final String HEADER_NAME = "X-Internal-Service-Key";
    private static final String HEALTH_PATH = "/api/users/test";
    private final List<byte[]> expectedKeys;

    public InternalServiceKeyFilter(String currentKey, String previousKey) {
        this.expectedKeys = new ArrayList<>(2);
        this.expectedKeys.add(validateAndEncode(currentKey));
        if (previousKey != null && !previousKey.isBlank()) {
            this.expectedKeys.add(validateAndEncode(previousKey));
        }
    }

    private byte[] validateAndEncode(String key) {
        if (key == null || key.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("IAM internal service key must contain at least 32 UTF-8 bytes");
        }
        return key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String requestPath = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && requestPath.startsWith(contextPath)) {
            requestPath = requestPath.substring(contextPath.length());
        }
        return ("GET".equals(request.getMethod()) && HEALTH_PATH.equals(requestPath))
                || request.getDispatcherType() == DispatcherType.ERROR;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String suppliedKey = request.getHeader(HEADER_NAME);
        byte[] candidate = suppliedKey == null ? new byte[0] : suppliedKey.getBytes(StandardCharsets.UTF_8);
        boolean accepted = false;
        for (byte[] expectedKey : expectedKeys) {
            accepted |= MessageDigest.isEqual(expectedKey, candidate);
        }
        if (!accepted) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        var authentication = new PreAuthenticatedAuthenticationToken(
                "myquiz-auth", null, List.of(new SimpleGrantedAuthority("ROLE_INTERNAL_SERVICE")));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        chain.doFilter(request, response);
    }
}
