package com.unitbv.myquiz.error.contract;

/**
 * Stable, client-facing error codes shared by the independent MyQuiz services.
 *
 * <p>The module intentionally uses primitive status values and message keys so
 * that consumers do not need a Spring Web dependency.</p>
 */
public enum ApiErrorCode {
    VALIDATION_FAILED(400, "error.validation-failed"),
    PAYLOAD_TOO_LARGE(413, "error.payload-too-large"),
    INVALID_ARGUMENT(400, "error.invalid-argument"),
    RESOURCE_NOT_FOUND(404, "error.resource-not-found"),
    QUESTION_NOT_FOUND(404, "error.question-not-found"),
    QUESTION_BANK_NOT_FOUND(404, "error.question-bank-not-found"),
    AUTHOR_NOT_FOUND(404, "error.author-not-found"),
    COURSE_NOT_FOUND(404, "error.course-not-found"),
    CONFLICT(409, "error.conflict"),
    TOO_MANY_REQUESTS(429, "error.too-many-requests"),
    ACCESS_DENIED(403, "error.access-denied"),
    AUTHENTICATION_REQUIRED(401, "error.authentication-required"),
    DEPENDENCY_UNAVAILABLE(503, "error.dependency-unavailable"),
    INTERNAL_ERROR(500, "error.internal-error");

    private final int defaultStatus;
    private final String messageKey;

    ApiErrorCode(int defaultStatus, String messageKey) {
        this.defaultStatus = defaultStatus;
        this.messageKey = messageKey;
    }

    public int defaultStatus() {
        return defaultStatus;
    }

    public String messageKey() {
        return messageKey;
    }

    public String titleKey() {
        return messageKey + ".title";
    }

    public String detailKey() {
        return messageKey + ".detail";
    }
}
