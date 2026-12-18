package com.unitbv.myquiz.thy.config;

import com.unitbv.myquiz.thy.interceptor.RequestLoggingInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.mockito.Mockito.mock;

class ThymeleafConfigTest {

    @Test
    void restTemplateUsesConfiguredApiTimeouts() {
        ThymeleafConfig config = new ThymeleafConfig(mock(RequestLoggingInterceptor.class));
        ReflectionTestUtils.setField(config, "apiConnectTimeoutMs", 2500);
        ReflectionTestUtils.setField(config, "apiReadTimeoutMs", 45000);

        RestTemplate restTemplate = config.restTemplate();
        SimpleClientHttpRequestFactory requestFactory = assertInstanceOf(
                SimpleClientHttpRequestFactory.class, restTemplate.getRequestFactory());

        assertEquals(2500, ReflectionTestUtils.getField(requestFactory, "connectTimeout"));
        assertEquals(45000, ReflectionTestUtils.getField(requestFactory, "readTimeout"));
    }
}
