package com.unitbv.myquiz.app.config;

import com.unitbv.myquiz.app.exception.ApiAccessDeniedHandler;
import com.unitbv.myquiz.app.exception.ApiAuthenticationEntryPoint;
import com.unitbv.myquiz.api.settings.ControllerSettings;
import jakarta.servlet.DispatcherType;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {
    private final JwtFilter jwtFilter;
    private final ApiAuthenticationEntryPoint authenticationEntryPoint;
    private final ApiAccessDeniedHandler accessDeniedHandler;

    public SecurityConfig(JwtFilter jwtFilter,
                          ApiAuthenticationEntryPoint authenticationEntryPoint,
                          ApiAccessDeniedHandler accessDeniedHandler) {
        this.jwtFilter = jwtFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
    }
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> {})  // Enable CORS with default CorsConfigurationSource bean
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(authorize -> authorize
                // Let framework error dispatch through so the real error is returned/logged.
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                // Public endpoints - no authentication required
                .requestMatchers(
                    "/error",
                    "/error/**",
                    "/api/system/health",
                    "/css/**",
                    "/js/**",
                    "/images/**",
                    "/swagger-ui.html",
                    "/swagger-ui/**",
                    "/v3/api-docs/**",
                    "/v3/api-docs",
                    "/swagger-resources/**",
                    "/webjars/**"
                ).permitAll()
                .requestMatchers("/api/upload/**").hasAuthority(ControllerSettings.PERMISSION_UPLOAD_FILES)
                // Sensitive system information requires the extended-statistics permission.
                .requestMatchers(HttpMethod.GET, "/api/system/info", "/api/system/database", "/api/system/metrics")
                    .hasAuthority(ControllerSettings.PERMISSION_VIEW_EXTENDED_STATISTICS)
                // Upload and restore/backup operations have dedicated permissions.
                .requestMatchers(HttpMethod.DELETE, "/api/data/deleteall")
                    .hasAuthority(ControllerSettings.PERMISSION_CLEAN_DATABASE)
                .requestMatchers(HttpMethod.GET, "/api/data/export-sql")
                    .hasAuthority(ControllerSettings.PERMISSION_BACKUP_DATABASE)
                .requestMatchers(HttpMethod.POST, "/api/data/import-sql")
                    .hasAuthority(ControllerSettings.PERMISSION_RESTORE_DATABASE)
                .requestMatchers(HttpMethod.GET, "/api/data/statistics")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_QUIZ)
                // Export and AI endpoints have dedicated permissions.
                .requestMatchers(HttpMethod.GET, "/api/courses/*/export-xml", "/api/question-banks/*/export-*")
                    .hasAuthority(ControllerSettings.PERMISSION_EXPORT_XML)
                .requestMatchers(HttpMethod.GET,
                    "/api/courses/duplicate-statistics",
                    "/api/courses/recompute-history",
                    "/api/questions/*/duplicates",
                    "/api/questions/course/*/with-duplicates",
                    "/api/duplicates/**")
                    .hasAuthority(ControllerSettings.PERMISSION_VIEW_QUESTION_DUPLICATES)
                .requestMatchers(HttpMethod.GET, "/api/courses/*/delete-duplicate-questions/status")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                .requestMatchers(HttpMethod.GET, "/api/courses/delete-duplicate-questions/jobs/**")
                      .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                .requestMatchers("/api/ollama/**")
                    .hasAuthority(ControllerSettings.PERMISSION_AI_TOOLS)
                .requestMatchers(HttpMethod.POST, "/api/questions/*/correction/**")
                    .hasAuthority(ControllerSettings.PERMISSION_AI_TOOLS)
                // Duplicate review is distinct from ordinary question reads.
                .requestMatchers(HttpMethod.PUT, "/api/duplicates/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                // Duplicate recomputation and cleanup mutate question data.
                .requestMatchers(HttpMethod.POST,
                    "/api/courses/*/recompute-duplicates",
                    "/api/courses/recompute-with-strategy",
                    "/api/courses/clear-duplicates",
                    "/api/courses/*/delete-duplicate-questions",
                    "/api/courses/recompute-history")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                .requestMatchers(HttpMethod.DELETE, "/api/courses/recompute-history/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                // CRUD permissions by business resource. More specific routes above take precedence.
                .requestMatchers(HttpMethod.GET, "/api/authors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_AUTHOR)
                .requestMatchers(HttpMethod.POST, "/api/authors/filter")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_AUTHOR)
                .requestMatchers(HttpMethod.POST, "/api/authors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_AUTHOR)
                .requestMatchers(HttpMethod.PUT, "/api/authors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_AUTHOR)
                .requestMatchers(HttpMethod.DELETE, "/api/authors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_AUTHOR)
                .requestMatchers(HttpMethod.GET, "/api/courses/**")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_COURSE)
                .requestMatchers(HttpMethod.POST, "/api/courses/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_COURSE)
                .requestMatchers(HttpMethod.PUT, "/api/courses/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_COURSE)
                .requestMatchers(HttpMethod.DELETE, "/api/courses/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_COURSE)
                .requestMatchers(HttpMethod.GET, "/api/question-banks/**")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_QUIZ)
                .requestMatchers(HttpMethod.POST, "/api/question-banks/filter")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_QUIZ)
                .requestMatchers(HttpMethod.POST, "/api/question-banks/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUIZ)
                .requestMatchers(HttpMethod.PUT, "/api/question-banks/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUIZ)
                .requestMatchers(HttpMethod.DELETE, "/api/question-banks/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUIZ)
                .requestMatchers(HttpMethod.GET, "/api/questions/**", "/api/errors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_QUESTION)
                .requestMatchers(HttpMethod.POST, "/api/questions/filter", "/api/errors/filter")
                    .hasAuthority(ControllerSettings.PERMISSION_READ_QUESTION)
                .requestMatchers(HttpMethod.POST, "/api/questions/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                .requestMatchers(HttpMethod.PUT, "/api/questions/**", "/api/errors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                .requestMatchers(HttpMethod.DELETE, "/api/questions/**", "/api/errors/**")
                    .hasAuthority(ControllerSettings.PERMISSION_MODIFY_QUESTION)
                // All other API endpoints require authentication (JWT token)
                .requestMatchers("/api/**").authenticated()
                // All other requests require authentication
                .anyRequest().authenticated()
            )
            .exceptionHandling(exceptionHandling -> exceptionHandling
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
