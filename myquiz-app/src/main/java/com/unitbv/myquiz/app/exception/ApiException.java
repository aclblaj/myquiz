package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

import java.util.Objects;

/** Base exception for errors that are safe to translate at the API boundary. */
public class ApiException extends RuntimeException {
    private final ApiErrorCode errorCode;

    public ApiException(ApiErrorCode errorCode) {
        this(errorCode, null, null);
    }

    public ApiException(ApiErrorCode errorCode, String technicalMessage) {
        this(errorCode, technicalMessage, null);
    }

    public ApiException(ApiErrorCode errorCode, String technicalMessage, Throwable cause) {
        super(technicalMessage != null ? technicalMessage : Objects.requireNonNull(errorCode, "errorCode").name(), cause);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode");
    }

    public ApiErrorCode getErrorCode() {
        return errorCode;
    }
}
