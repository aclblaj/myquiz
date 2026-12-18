package com.unitbv.myquiz.thy.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Resolves the IAM admin API base from the configured auth API endpoint. */
@Component
public class AdminApiUrlProvider {
    private final String adminApiBaseUrl;

    public AdminApiUrlProvider(@Value("${AUTH_API_URL}") String authApiUrl) {
        String normalizedAuthApiUrl = authApiUrl == null ? "" : authApiUrl.replaceAll("/+$", "");
        String authApiSuffix = "/api/auth";
        if (!normalizedAuthApiUrl.endsWith(authApiSuffix)) {
            throw new IllegalArgumentException("AUTH_API_URL must end with /api/auth");
        }
        this.adminApiBaseUrl = normalizedAuthApiUrl.substring(
                0, normalizedAuthApiUrl.length() - authApiSuffix.length()) + "/api/admin";
    }

    public String getAdminApiBaseUrl() {
        return adminApiBaseUrl;
    }
}
