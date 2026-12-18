package com.unitbv.myquiz.app.config;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.Components;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Arrays;
import java.util.Locale;

/**
 * Centralized OpenAPI Configuration for MyQuiz Application
 *
 * This configuration provides:
 * - API documentation for all REST endpoints
 * - Interactive Swagger UI interface
 * - Standardized API responses and error handling
 * - Security documentation
 * - API versioning support
 *
 * Local run (default application port): http://localhost:8080/swagger-ui.html
 * Docker Compose dev profile (default host port): http://localhost:8082/swagger-ui.html
 * The OpenAPI JSON is available at /v3/api-docs on the same host and port.
 */
@Configuration
public class OpenApiConfig {

    /**
     * Main OpenAPI configuration bean
     * Defines the complete API specification for MyQuiz application
     */
    @Bean
    public OpenAPI myQuizOpenAPI() {
        return new OpenAPI()
                .info(createApiInfo())
                .servers(createServers())
                .tags(createTags())
                .components(createComponents())
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    /**
     * Adds the shared request-level error responses after Springdoc has discovered operations.
     * Health/status payloads remain legacy contracts and are intentionally excluded.
     */
    @Bean
    public OpenApiCustomizer errorResponsesOpenApiCustomizer() {
        return openAPI -> {
            if (openAPI.getPaths() == null) {
                return;
            }
            openAPI.getPaths().forEach((path, pathItem) -> {
                if (isSpecialPayloadPath(path) || pathItem == null) {
                    return;
                }
                for (Operation operation : pathItem.readOperations()) {
                    addErrorResponses(operation);
                }
            });
        };
    }

    /**
     * Creates comprehensive API information
     */
    private Info createApiInfo() {
        return new Info()
                .title("MyQuiz API")
                .description("""
                    # MyQuiz REST API Documentation
                    
                    MyQuiz is a comprehensive quiz management system that provides:
                    
                    ## Features
                    - **Question Management**: Create, edit, and delete quiz questions
                    - **QuestionBank Management**: Organize questions into quizzes by course and author
                    - **Author Management**: Track question authors and their contributions
                    - **AI Integration**: Generate and improve questions using Ollama AI
                    - **Course Management**: Organize content by academic courses
                    - **Error Tracking**: Monitor and resolve content issues
                    
                    ## API Endpoints
                    This API provides RESTful endpoints for all major functionality:
                    - Questions CRUD operations
                    - AI-powered question generation and correction
                    - QuestionBank and course management
                    - Author tracking and statistics
                    
                    ## Authentication
                    Endpoints may use JWT Bearer authentication. The effective route policy is
                    controlled by the active Spring Security profile and must be verified in the
                    deployment configuration.
                    
                    ## Response Format
                    All API responses follow standard HTTP status codes:
                    - 200: Success
                    - 201: Created
                    - 400: Bad Request
                    - 404: Not Found
                    - 500: Internal Server Error
                    """)
                .version("1.0.0")
                .contact(createContact())
                .license(createLicense());
    }

    /**
     * Creates contact information for API maintainers
     */
    private Contact createContact() {
        return new Contact()
                .name("MyQuiz Development Team")
                .email("support@myquiz.unitbv.com")
                .url("https://github.com/unitbv/myquiz");
    }

    /**
     * Creates license information
     */
    private License createLicense() {
        return new License()
                .name("MIT License")
                .url("https://opensource.org/licenses/MIT");
    }

    /**
     * Creates server configurations for different environments
     */
    private List<Server> createServers() {
        return List.of(
                new Server()
                        .url("/")
                        .description("Current application origin")
        );
    }

    /**
     * Creates API tags for grouping endpoints
     */
    private List<Tag> createTags() {
        return List.of(
                new Tag()
                        .name("Questions")
                        .description("Question management operations - Create, read, update, and delete quiz questions"),
                new Tag()
                        .name("AI Assistant")
                        .description("Ollama AI integration for question generation and improvement"),
                new Tag()
                        .name("Question Banks")
                        .description("Question bank management operations"),
                new Tag()
                        .name("Authors")
                        .description("Author management and tracking operations"),
                new Tag()
                        .name("Courses")
                        .description("Course management and organization operations"),
                new Tag()
                        .name("Errors")
                        .description("Question error management"),
                new Tag()
                        .name("Duplicates")
                        .description("Individual duplicate-link management"),
                new Tag()
                        .name("System")
                        .description("System health and information operations"),
                new Tag()
                        .name("Data Management")
                        .description("Data cleanup and management operations"),
                new Tag()
                        .name("Upload")
                        .description("File upload operations for question banks and questions")
        );
    }

    /**
     * Creates reusable components including security schemes and response schemas
     */
    private Components createComponents() {
        return new Components()
                .addSecuritySchemes("bearerAuth", createSecurityScheme())
                .addSchemas("ApiError", createApiErrorSchema())
                .addResponses("BadRequest", createErrorResponse("Validation failed"))
                .addResponses("PayloadTooLarge", createErrorResponse("Uploaded payload exceeds configured limits"))
                .addResponses("Unauthorized", createErrorResponse("Authentication required"))
                .addResponses("Forbidden", createErrorResponse("Access denied"))
                .addResponses("NotFound", createErrorResponse("Resource not found"))
                .addResponses("Conflict", createErrorResponse("Conflict"))
                .addResponses("InternalServerError", createErrorResponse("Internal server error"))
                .addResponses("ServiceUnavailable", createErrorResponse("Dependency unavailable"))
                .addSchemas("SuccessResponse", createSuccessResponseSchema());
    }

    /**
     * Creates security scheme for future authentication implementation
     */
    private SecurityScheme createSecurityScheme() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("JWT Bearer token authentication; availability depends on the active security policy.");
    }

    private Schema<?> createApiErrorSchema() {
        Schema<Object> violationSchema = new Schema<>()
                .type("object")
                .addProperty("field", new Schema<>().type("string"))
                .addProperty("message", new Schema<>().type("string"));

        return new Schema<>()
                .type("object")
                .addProperty("type", new Schema<>().type("string").format("uri"))
                .addProperty("title", new Schema<>().type("string"))
                .addProperty("status", new Schema<>().type("integer").format("int32"))
                .addProperty("detail", new Schema<>().type("string"))
                .addProperty("instance", new Schema<>().type("string").format("uri"))
                .addProperty("code", new Schema<>().type("string")._enum(
                        Arrays.stream(ApiErrorCode.values()).map(Enum::name).toList()))
                .addProperty("traceId", new Schema<>().type("string"))
                .addProperty("violations", new Schema<>().type("array").items(violationSchema));
    }

    private ApiResponse createErrorResponse(String description) {
        return new ApiResponse()
                .description(description)
                .content(new io.swagger.v3.oas.models.media.Content()
                        .addMediaType("application/problem+json",
                                new io.swagger.v3.oas.models.media.MediaType()
                                        .schema(new Schema<>().$ref("#/components/schemas/ApiError"))));
    }

    private void addErrorResponses(Operation operation) {
        if (operation == null) {
            return;
        }
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }
        addResponseIfAbsent(responses, "400", "#/components/responses/BadRequest");
        addResponseIfAbsent(responses, "413", "#/components/responses/PayloadTooLarge");
        addResponseIfAbsent(responses, "401", "#/components/responses/Unauthorized");
        addResponseIfAbsent(responses, "403", "#/components/responses/Forbidden");
        addResponseIfAbsent(responses, "404", "#/components/responses/NotFound");
        addResponseIfAbsent(responses, "409", "#/components/responses/Conflict");
        addResponseIfAbsent(responses, "500", "#/components/responses/InternalServerError");
        addResponseIfAbsent(responses, "503", "#/components/responses/ServiceUnavailable");
    }

    private void addResponseIfAbsent(ApiResponses responses, String status, String reference) {
        if (!responses.containsKey(status)) {
            responses.addApiResponse(status, new ApiResponse().$ref(reference));
        }
    }

    private boolean isSpecialPayloadPath(String path) {
        String normalized = path == null ? "" : path.toLowerCase(Locale.ROOT);
        return normalized.contains("/health")
                || normalized.contains("/status")
                || normalized.contains("/actuator");
    }

    /**
     * Creates success response schema for consistent success responses
     */
    private io.swagger.v3.oas.models.media.Schema<?> createSuccessResponseSchema() {
        return new io.swagger.v3.oas.models.media.Schema<>()
                .type("object")
                .addProperty("message", new io.swagger.v3.oas.models.media.Schema<>().type("string"))
                .addProperty("timestamp", new io.swagger.v3.oas.models.media.Schema<>().type("string").format("date-time"))
                .addProperty("data", new io.swagger.v3.oas.models.media.Schema<>().type("object"));
    }
}
