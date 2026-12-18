package com.unitbv.myquiz.app.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unitbv.myquiz.app.exception.ApiAccessDeniedHandler;
import com.unitbv.myquiz.app.exception.ApiAuthenticationEntryPoint;
import com.unitbv.myquiz.app.exception.ApiProblemResponseWriter;
import com.unitbv.myquiz.app.exception.ProblemDetailFactory;
import com.unitbv.myquiz.app.exception.PublicErrorCatalog;
import com.unitbv.myquiz.app.exception.RequestCorrelationFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import io.jsonwebtoken.JwtException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityFilterChainErrorHandlingTest {

    private AnnotationConfigApplicationContext context;
    private MockMvc mockMvc;
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("error.authentication-required.title", Locale.ENGLISH,
                "Authentication required");
        messages.addMessage("error.authentication-required.detail", Locale.ENGLISH,
                "Authentication is required to access this resource.");

        ObjectMapper objectMapper = new ObjectMapper();
        ProblemDetailFactory factory = new ProblemDetailFactory(new PublicErrorCatalog(messages));
        jwtUtil = mock(JwtUtil.class);
        when(jwtUtil.extractUsername("malformed-token")).thenThrow(new JwtException("malformed token"));
        stubToken("read-course-token", Set.of("READ_COURSE"));
        stubToken("read-author-token", Set.of("READ_AUTHOR"));
        stubToken("read-quiz-token", Set.of("READ_QUIZ"));
        stubToken("modify-course-token", Set.of("MODIFY_COURSE"));
        stubToken("modify-question-token", Set.of("MODIFY_QUESTION"));
        stubToken("duplicate-read-token", Set.of("VIEW_QUESTION_DUPLICATES"));
        stubToken("export-token", Set.of("EXPORT_XML"));
        JwtFilter jwtFilter = new JwtFilter(jwtUtil);
        ApiProblemResponseWriter responseWriter = new ApiProblemResponseWriter(objectMapper, factory);
        ApiAuthenticationEntryPoint entryPoint = new ApiAuthenticationEntryPoint(responseWriter);
        ApiAccessDeniedHandler deniedHandler = new ApiAccessDeniedHandler(responseWriter);

        context = new AnnotationConfigApplicationContext();
        context.registerBean(ObjectMapper.class, () -> objectMapper);
        context.registerBean(JwtFilter.class, () -> jwtFilter);
        context.registerBean(ApiAuthenticationEntryPoint.class, () -> entryPoint);
        context.registerBean(ApiAccessDeniedHandler.class, () -> deniedHandler);
        context.registerBean(CorsConfigurationSource.class, () -> this::corsConfiguration);
        context.register(SecurityConfig.class);
        context.refresh();

        FilterChainProxy filterChain = context.getBean(FilterChainProxy.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .addFilters(new RequestCorrelationFilter(), filterChain)
                .build();
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void protectedApiRequestUsesProblemDetailThroughFullFilterChain() throws Exception {
        mockMvc.perform(get("/api/filter-probe")
                        .header(RequestCorrelationFilter.HEADER_NAME, "filter-chain-401"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.properties.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.properties.traceId").value("filter-chain-401"));
    }

    @Test
    void publicApiDocsRouteRemainsAccessibleThroughFullFilterChain() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().string("openapi"));
    }

    @Test
    void staleUserLookupPathIsNotPublic() throws Exception {
        mockMvc.perform(get("/api/users/find/admin"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void malformedBearerTokenUsesStableProblemDetailThroughFullFilterChain() throws Exception {
        mockMvc.perform(get("/api/filter-probe")
                        .header("Authorization", "Bearer malformed-token")
                        .header(RequestCorrelationFilter.HEADER_NAME, "filter-chain-invalid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.properties.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.properties.traceId").value("filter-chain-invalid-token"));
    }

    @Test
    void courseReadPermissionDoesNotAuthorizeCourseMutation() throws Exception {
        mockMvc.perform(get("/api/courses").header("Authorization", "Bearer read-course-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/courses").header("Authorization", "Bearer read-course-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void coursePermissionDoesNotAuthorizeQuestionDuplicateMutation() throws Exception {
        mockMvc.perform(post("/api/courses/1/recompute-duplicates")
                        .header("Authorization", "Bearer modify-course-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/courses/1/recompute-duplicates")
                        .header("Authorization", "Bearer modify-question-token"))
                .andExpect(status().isOk());
    }

    @Test
    void courseReadPermissionDoesNotAuthorizeExport() throws Exception {
        mockMvc.perform(get("/api/courses/1/export-xml")
                        .header("Authorization", "Bearer read-course-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/courses/1/export-xml")
                        .header("Authorization", "Bearer export-token"))
                .andExpect(status().isOk());
    }

    @Test
    void courseReadPermissionDoesNotAuthorizeDuplicateDeletionJobStatus() throws Exception {
        mockMvc.perform(get("/api/courses/delete-duplicate-questions/jobs/11111111-1111-1111-1111-111111111111")
                        .header("Authorization", "Bearer read-course-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/courses/delete-duplicate-questions/jobs/11111111-1111-1111-1111-111111111111")
                        .header("Authorization", "Bearer modify-question-token"))
                .andExpect(status().isOk());
    }

    @Test
    void questionReadPermissionDoesNotAuthorizeDuplicateReview() throws Exception {
        mockMvc.perform(get("/api/questions/1/duplicates")
                        .header("Authorization", "Bearer read-course-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/questions/1/duplicates")
                        .header("Authorization", "Bearer duplicate-read-token"))
                .andExpect(status().isOk());
    }

    @Test
    void postFiltersUseReadPermissionsRatherThanMutationPermissions() throws Exception {
        mockMvc.perform(post("/api/authors/filter")
                        .header("Authorization", "Bearer read-author-token"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/question-banks/filter")
                        .header("Authorization", "Bearer read-quiz-token"))
                .andExpect(status().isOk());
    }

    private void stubToken(String token, Set<String> permissions) {
        when(jwtUtil.extractUsername(token)).thenReturn("test-user");
        when(jwtUtil.validateToken(token)).thenReturn(true);
        when(jwtUtil.extractRoles(token)).thenReturn(Set.of());
        when(jwtUtil.extractPermissions(token)).thenReturn(permissions);
    }

    private CorsConfiguration corsConfiguration(HttpServletRequest request) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(List.of("*"));
        configuration.setAllowedMethods(List.of(HttpMethod.GET.name(), HttpMethod.POST.name(),
                HttpMethod.PUT.name(), HttpMethod.DELETE.name(), HttpMethod.OPTIONS.name()));
        configuration.setAllowedHeaders(List.of("*"));
        return configuration;
    }

    @RestController
    static class ProbeController {
        @GetMapping("/api/filter-probe")
        String protectedEndpoint() {
            return "protected";
        }

        @GetMapping("/api/courses")
        String courses() {
            return "courses";
        }

        @org.springframework.web.bind.annotation.PostMapping("/api/courses")
        String createCourse() {
            return "created";
        }

        @org.springframework.web.bind.annotation.PostMapping("/api/courses/1/recompute-duplicates")
        String recomputeDuplicates() {
            return "recomputed";
        }

        @GetMapping("/api/courses/1/export-xml")
        String exportCourse() {
            return "exported";
        }

        @GetMapping("/api/courses/delete-duplicate-questions/jobs/{jobId}")
        String duplicateDeletionJob() {
            return "job";
        }

        @GetMapping("/api/questions/1/duplicates")
        String questionDuplicates() {
            return "duplicates";
        }

        @org.springframework.web.bind.annotation.PostMapping("/api/authors/filter")
        String filterAuthors() {
            return "authors";
        }

        @org.springframework.web.bind.annotation.PostMapping("/api/question-banks/filter")
        String filterQuestionBanks() {
            return "question-banks";
        }

        @GetMapping("/v3/api-docs")
        String apiDocs() {
            return "openapi";
        }
    }
}
