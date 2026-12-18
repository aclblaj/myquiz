package com.unitbv.myquiz.thy.service;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/** Shared typed transport for Thymeleaf calls to the business API. */
@Service
public class BusinessApiClient {
    private final RestTemplate restTemplate;

    public BusinessApiClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public <T> ResponseEntity<T> exchange(String url, HttpMethod method, HttpEntity<?> request,
                                          Class<T> responseType) {
        return restTemplate.exchange(url, method, request, responseType);
    }

    public <T> ResponseEntity<T> exchange(String url, HttpMethod method, HttpEntity<?> request,
                                          ParameterizedTypeReference<T> responseType) {
        return restTemplate.exchange(url, method, request, responseType);
    }

    public <T> ResponseEntity<T> postForEntity(String url, HttpEntity<?> request, Class<T> responseType) {
        return restTemplate.postForEntity(url, request, responseType);
    }

    public void put(String url, HttpEntity<?> request) {
        restTemplate.put(url, request);
    }
}
