package com.unitbv.myquiz.auth.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.ReloadableResourceBundleMessageSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;

import java.nio.charset.StandardCharsets;

@Configuration(proxyBeanMethods = false)
public class ErrorHandlingConfiguration {
    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    ObjectMapper apiErrorObjectMapper() {
        return new ObjectMapper();
    }

    @Bean(name = "apiErrorMessageSource")
    MessageSource apiErrorMessageSource() {
        ReloadableResourceBundleMessageSource source = new ReloadableResourceBundleMessageSource();
        source.setBasenames("classpath:/error-messages", "classpath:/error-messages-auth");
        source.setDefaultEncoding(StandardCharsets.UTF_8.name());
        source.setFallbackToSystemLocale(false);
        source.setUseCodeAsDefaultMessage(true);
        return source;
    }
}
