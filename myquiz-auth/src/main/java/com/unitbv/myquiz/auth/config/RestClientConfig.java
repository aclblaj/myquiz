package com.unitbv.myquiz.auth.config;

import org.slf4j.MDC;
import com.unitbv.myquiz.auth.exception.RequestCorrelationFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestTemplate;

/**
 * Configuration for REST client beans used by myquiz-auth service.
 * Provides RestTemplate for communication with myquiz-iam service.
 */
@Configuration
public class RestClientConfig {
    @Value("${iam.internal-service-key}")
    private String internalServiceKey;

    @Bean
    public RestTemplate restTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        restTemplate.getInterceptors().add(requestCorrelationInterceptor());
        if (internalServiceKey != null) {
            if (internalServiceKey.getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 32) {
                throw new IllegalStateException("IAM internal service key must contain at least 32 UTF-8 bytes");
            }
            restTemplate.getInterceptors().add((request, body, execution) -> {
                request.getHeaders().set("X-Internal-Service-Key", internalServiceKey);
                return execution.execute(request, body);
            });
        }
        return restTemplate;
    }

    ClientHttpRequestInterceptor requestCorrelationInterceptor() {
        return (request, body, execution) -> {
            String traceId = MDC.get(RequestCorrelationFilter.MDC_KEY);
            if (traceId != null && !traceId.isBlank()
                    && request.getHeaders().getFirst(RequestCorrelationFilter.HEADER_NAME) == null) {
                request.getHeaders().set(RequestCorrelationFilter.HEADER_NAME, traceId);
            }
            return execution.execute(request, body);
        };
    }
}

