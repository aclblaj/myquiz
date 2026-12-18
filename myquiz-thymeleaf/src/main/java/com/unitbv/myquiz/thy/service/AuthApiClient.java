package com.unitbv.myquiz.thy.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/** HTTP client for public auth endpoints used by the Thymeleaf login and registration flows. */
@Service
public class AuthApiClient {
    private final RestTemplate restTemplate;
    private final String authApiUrl;

    public AuthApiClient(RestTemplate restTemplate, @Value("${AUTH_API_URL}") String authApiUrl) {
        this.restTemplate = restTemplate;
        this.authApiUrl = authApiUrl == null ? "" : authApiUrl.replaceAll("/+$", "");
    }

    public <T> ResponseEntity<T> post(String path, HttpEntity<?> request, Class<T> responseType) {
        if (path == null || !path.matches("/[a-zA-Z0-9/-]+")) {
            throw new IllegalArgumentException("Auth API path must be a relative endpoint path");
        }
        return restTemplate.postForEntity(authApiUrl + path, request, responseType);
    }
}
