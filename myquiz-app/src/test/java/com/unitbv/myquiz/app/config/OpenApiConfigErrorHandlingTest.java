package com.unitbv.myquiz.app.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class OpenApiConfigErrorHandlingTest {

    @Test
    void documentsSharedProblemDetailContractAndRequestLevelResponses() {
        OpenApiConfig config = new OpenApiConfig();
        OpenAPI openApi = config.myQuizOpenAPI();

        assertNull(openApi.getComponents().getSchemas().get("ErrorResponse"));
        assertNotNull(openApi.getComponents().getSchemas().get("ApiError"));
        assertNotNull(openApi.getComponents().getSchemas().get("ApiError").getProperties().get("code"));
        assertNotNull(openApi.getComponents().getSchemas().get("ApiError").getProperties().get("traceId"));
        assertNotNull(openApi.getComponents().getResponses().get("BadRequest"));
        assertNotNull(openApi.getComponents().getResponses().get("ServiceUnavailable"));

        Operation questionOperation = new Operation().responses(new ApiResponses());
        Operation healthOperation = new Operation().responses(new ApiResponses());
        openApi.setPaths(new Paths()
                .addPathItem("/questions", new PathItem().get(questionOperation))
                .addPathItem("/system/health", new PathItem().get(healthOperation)));

        config.errorResponsesOpenApiCustomizer().customise(openApi);

        assertEquals("#/components/responses/BadRequest",
                questionOperation.getResponses().get("400").get$ref());
        assertEquals("#/components/responses/ServiceUnavailable",
                questionOperation.getResponses().get("503").get$ref());
        assertFalse(healthOperation.getResponses().containsKey("400"));
        assertFalse(healthOperation.getResponses().containsKey("503"));
    }
}
