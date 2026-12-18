package com.unitbv.myquiz.thy.service;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;

/** HTTP client for IAM administration endpoints exposed alongside the auth API. */
@Service
public class AdminApiClient {
    private final RestTemplate restTemplate;
    private final AdminApiUrlProvider urlProvider;

    public AdminApiClient(RestTemplate restTemplate, AdminApiUrlProvider urlProvider) {
        this.restTemplate = restTemplate;
        this.urlProvider = urlProvider;
    }

    public <T> ResponseEntity<T> exchange(String path, HttpMethod method, HttpEntity<?> request,
                                          Class<T> responseType) {
        return restTemplate.exchange(url(path), method, request, responseType);
    }

    public <T> ResponseEntity<T> exchange(String path, Map<String, ?> queryParams, HttpMethod method,
                                          HttpEntity<?> request, Class<T> responseType) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(url(path));
        queryParams.forEach(uri::queryParam);
        URI requestUri = uri.build().encode().toUri();
        return restTemplate.exchange(requestUri, method, request, responseType);
    }

    public <T> ResponseEntity<T> exchange(String path, HttpMethod method, HttpEntity<?> request,
                                          ParameterizedTypeReference<T> responseType) {
        return restTemplate.exchange(url(path), method, request, responseType);
    }

    private String url(String path) {
        if (path == null || path.isBlank() || path.contains("?") || path.contains("#")) {
            throw new IllegalArgumentException("Admin API path must be a non-empty path without query or fragment");
        }
        return urlProvider.getAdminApiBaseUrl() + (path.startsWith("/") ? path : "/" + path);
    }
}
