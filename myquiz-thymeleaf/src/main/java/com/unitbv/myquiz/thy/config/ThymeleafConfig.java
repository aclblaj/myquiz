package com.unitbv.myquiz.thy.config;

import com.unitbv.myquiz.thy.interceptor.RequestLoggingInterceptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Configuration class for Thymeleaf module.
 * Configures REST template and registers interceptors for request logging.
 */
@Configuration
public class ThymeleafConfig implements WebMvcConfigurer {

    private final RequestLoggingInterceptor requestLoggingInterceptor;

    @Value("${myquiz.api.connect-timeout-ms:5000}")
    private int apiConnectTimeoutMs;

    @Value("${myquiz.api.read-timeout-ms:120000}")
    private int apiReadTimeoutMs;

    @Autowired
    public ThymeleafConfig(RequestLoggingInterceptor requestLoggingInterceptor) {
        this.requestLoggingInterceptor = requestLoggingInterceptor;
    }

    /**
     * Configures RestTemplate bean for API communication.
     */
    @Bean
    public RestTemplate restTemplate() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(apiConnectTimeoutMs);
        requestFactory.setReadTimeout(apiReadTimeoutMs);
        return new RestTemplate(requestFactory);
    }

    /**
     * Registers interceptors for all requests.
     * Adds request logging interceptor for debugging and monitoring.
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(requestLoggingInterceptor)
                .addPathPatterns("/**")  // Apply to all paths
                .excludePathPatterns(    // Exclude static resources
                        "/css/**",
                        "/js/**",
                        "/images/**",
                        "/webjars/**",
                        "/favicon.ico",
                        "/error"
                );
    }
}

