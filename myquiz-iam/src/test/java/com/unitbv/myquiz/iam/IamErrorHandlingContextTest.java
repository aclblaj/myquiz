package com.unitbv.myquiz.iam;

import com.unitbv.myquiz.iam.exception.RequestCorrelationFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = MyQuizIamApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:myquiz-iam-error-contract;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "iam.internal-service-key-previous=iam-previous-internal-key-for-rotation-test",
                "spring.sql.init.mode=never",
                "spring.jpa.defer-datasource-initialization=false"
        })
class IamErrorHandlingContextTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterChainProxy filterChain;

    @Autowired
    private RequestCorrelationFilter requestCorrelationFilter;

    @Value("${iam.internal-service-key}")
    private String internalServiceKey;

    @Value("${iam.internal-service-key-previous}")
    private String previousInternalServiceKey;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(requestCorrelationFilter, filterChain)
                .build();
    }

    @Test
    void notFoundUsesSharedProblemDetailContract() throws Exception {
        mockMvc.perform(get("/api/users/999999")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-not-found-404"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.traceId").value("iam-not-found-404"));
    }

    @Test
    void healthIsPublicButUserDataRequiresInternalServiceKey() throws Exception {
        mockMvc.perform(get("/api/users/test"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users")
                        .header("X-Internal-Service-Key", "incorrect-internal-key-value-000000"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/users")
                        .header("X-Internal-Service-Key", previousInternalServiceKey))
                .andExpect(status().isOk());

    }

    @Test
    void internalCredentialVerificationReturnsGenericFailureWithoutPasswordHash() throws Exception {
        mockMvc.perform(post("/api/internal/users/verify-credentials")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"missing-user\",\"password\":\"test-only-password\"}"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"valid\":false,\"id\":null,\"username\":null,\"email\":null}"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("hashedPassword"))));
    }

    @Test
    void internalCredentialVerificationRejectsBlankInput() throws Exception {
        mockMvc.perform(post("/api/internal/users/verify-credentials")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\" \",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void invalidRegistrationUsesSharedValidationContract() throws Exception {
        mockMvc.perform(post("/api/users/create")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-validation-400")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"\",\"email\":\"invalid\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").value("iam-validation-400"))
                .andExpect(jsonPath("$.violations").isArray())
                .andExpect(jsonPath("$.violations").isNotEmpty());
    }

    @Test
    void knownRoleNameConflictUsesSharedProblemDetailContract() throws Exception {
        String role = "{\"name\":\"DUPLICATE_ROLE\",\"description\":\"Duplicate test role\"}";

        mockMvc.perform(post("/api/roles")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-role-create-201")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(role))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/roles")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-role-conflict-409")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(role))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.traceId").value("iam-role-conflict-409"));
    }

    @Test
    void invalidRoleNameUsesSharedProblemDetailContract() throws Exception {
        mockMvc.perform(post("/api/roles")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-role-invalid-400")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  \",\"description\":\"Invalid role\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_ARGUMENT"))
                .andExpect(jsonPath("$.traceId").value("iam-role-invalid-400"));
    }

    @Test
    void nullRolePayloadUsesSharedProblemDetailContract() throws Exception {
        mockMvc.perform(post("/api/roles")
                        .header("X-Internal-Service-Key", internalServiceKey)
                        .header(RequestCorrelationFilter.HEADER_NAME, "iam-role-null-400")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("null"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.traceId").value("iam-role-null-400"));
    }
}
