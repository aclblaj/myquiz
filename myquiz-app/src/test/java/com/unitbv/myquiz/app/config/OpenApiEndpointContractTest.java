package com.unitbv.myquiz.app.config;

import com.unitbv.myquiz.app.MyQuizApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = MyQuizApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:myquiz-openapi;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.sql.init.mode=never",
                "springdoc.api-docs.enabled=true",
                "springdoc.swagger-ui.enabled=false",
                "FRONTEND_URL=http://localhost:8080",
                "jwt.secret=myquiz-shared-secret-key-for-all-services-at-least-256-bits"
        })
class OpenApiEndpointContractTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private FilterChainProxy filterChain;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(filterChain)
                .build();
    }

    @Test
    void generatedApiDocsExposeCentralErrorContract() throws Exception {
        mockMvc.perform(get("/v3/api-docs").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.components.schemas.ApiError").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.code").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError.properties.traceId").exists())
                .andExpect(jsonPath("$.components.responses.BadRequest").exists())
                .andExpect(jsonPath("$.components.responses.ServiceUnavailable").exists());
    }

    @Test
    void generatedApiDocsDeclareFilterValidationResponses() throws Exception {
        mockMvc.perform(get("/v3/api-docs").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/questions/filter'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/question-banks/filter'].post.responses['400']").exists())
                .andExpect(jsonPath("$.paths['/api/authors/filter'].post.responses['400']").exists());
    }

    @Test
    void generatedApiDocsPreserveBinaryExportMediaTypes() throws Exception {
        mockMvc.perform(get("/v3/api-docs").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/courses/{id}/export-xml'].get.responses['200'].content['application/xml']").exists())
                .andExpect(jsonPath("$.paths['/api/question-banks/{id}/export-xml'].get.responses['200'].content['application/xml']").exists())
                .andExpect(jsonPath("$.paths['/api/question-banks/{id}/export-mc'].get.responses['200'].content['text/csv']").exists())
                .andExpect(jsonPath("$.paths['/api/question-banks/{id}/export-tf'].get.responses['200'].content['text/csv']").exists());
    }
}
