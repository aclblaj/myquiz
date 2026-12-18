package com.unitbv.myquiz.thy.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Enables CSRF protection for browser form submissions.
 * Authentication and authorization remain in the existing Thymeleaf session layer.
 */
@Configuration
public class WebSecurityConfig {

    @Bean
    SecurityFilterChain webSecurityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll());
        // Keep Spring Security's synchronizer-token protection enabled for unsafe methods.
        return http.build();
    }
}
