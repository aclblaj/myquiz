package com.unitbv.myquiz.thy.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Converts the REST error contract into safe, operation-independent UI data.
 * The remote {@code detail} is parsed only for diagnostics; user-facing text
 * always comes from the shared error code mapping.
 */
@Component
public class ApiErrorTranslator {

    private final ObjectMapper objectMapper;

    public ApiErrorTranslator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public UiError translate(Throwable failure, String fallbackMessage) {
        HttpStatusCode status = statusOf(failure);
        JsonNode payload = payloadOf(failure);
        ApiErrorCode code = codeOf(payload);
        if (code == null && status != null) {
            code = codeForStatus(status.value());
        }
        if (code == null && failure instanceof RestClientException) {
            code = ApiErrorCode.DEPENDENCY_UNAVAILABLE;
        }
        if (code == null && failure instanceof IllegalArgumentException) {
            code = ApiErrorCode.INVALID_ARGUMENT;
        }
        if (code == null) {
            code = ApiErrorCode.INTERNAL_ERROR;
        }

        String traceId = text(payload, "traceId");
        return new UiError(code, traceId, messageFor(code, fallbackMessage));
    }

    public UiError fromStatus(HttpStatusCode status, String fallbackMessage) {
        ApiErrorCode code = status == null ? ApiErrorCode.INTERNAL_ERROR : codeForStatus(status.value());
        return new UiError(code, null, messageFor(code, fallbackMessage));
    }

    private HttpStatusCode statusOf(Throwable failure) {
        return failure instanceof HttpStatusCodeException exception ? exception.getStatusCode() : null;
    }

    private JsonNode payloadOf(Throwable failure) {
        if (!(failure instanceof HttpStatusCodeException exception)
                || exception.getResponseBodyAsString() == null
                || exception.getResponseBodyAsString().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(exception.getResponseBodyAsString());
        } catch (Exception ignored) {
            return null;
        }
    }

    private ApiErrorCode codeOf(JsonNode payload) {
        String code = text(payload, "code");
        if (code == null) {
            return null;
        }
        try {
            return ApiErrorCode.valueOf(code);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String text(JsonNode payload, String field) {
        if (payload == null || !payload.hasNonNull(field) || !payload.get(field).isTextual()) {
            return null;
        }
        String value = payload.get(field).asText();
        return value.isBlank() ? null : value;
    }

    private ApiErrorCode codeForStatus(int status) {
        return switch (status) {
            case 400 -> ApiErrorCode.VALIDATION_FAILED;
            case 413 -> ApiErrorCode.PAYLOAD_TOO_LARGE;
            case 401 -> ApiErrorCode.AUTHENTICATION_REQUIRED;
            case 403 -> ApiErrorCode.ACCESS_DENIED;
            case 404 -> ApiErrorCode.RESOURCE_NOT_FOUND;
            case 409 -> ApiErrorCode.CONFLICT;
            case 429 -> ApiErrorCode.TOO_MANY_REQUESTS;
            case 503 -> ApiErrorCode.DEPENDENCY_UNAVAILABLE;
            default -> status >= 500
                    ? ApiErrorCode.INTERNAL_ERROR
                    : ApiErrorCode.INVALID_ARGUMENT;
        };
    }

    private String messageFor(ApiErrorCode code, String fallbackMessage) {
        return switch (code) {
            case VALIDATION_FAILED, INVALID_ARGUMENT -> "Please check the submitted values.";
            case PAYLOAD_TOO_LARGE -> "The uploaded file or archive exceeds the configured size limits.";
            case RESOURCE_NOT_FOUND -> "The requested resource was not found.";
            case QUESTION_NOT_FOUND -> "The requested question was not found.";
            case QUESTION_BANK_NOT_FOUND -> "The requested question bank was not found.";
            case AUTHOR_NOT_FOUND -> "The requested author was not found.";
            case COURSE_NOT_FOUND -> "The requested course was not found.";
            case CONFLICT -> "The request conflicts with the current state.";
            case TOO_MANY_REQUESTS -> "Too many login attempts. Please try again later.";
            case ACCESS_DENIED -> "You do not have permission to perform this operation.";
            case AUTHENTICATION_REQUIRED -> "Your session has expired. Please log in again.";
            case DEPENDENCY_UNAVAILABLE -> "A required service is temporarily unavailable. Please try again later.";
            case INTERNAL_ERROR -> fallbackMessage == null || fallbackMessage.isBlank()
                    ? "An unexpected error occurred. Please try again later."
                    : fallbackMessage;
        };
    }

    public record UiError(ApiErrorCode code, String traceId, String message) {
    }
}
