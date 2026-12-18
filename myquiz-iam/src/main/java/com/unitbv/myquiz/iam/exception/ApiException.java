package com.unitbv.myquiz.iam.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

/** Base exception translated by the IAM API boundary. */
public class ApiException extends RuntimeException {
    private final ApiErrorCode errorCode;

    public ApiException(ApiErrorCode errorCode) {
        this(errorCode, null, null);
    }

    public ApiException(ApiErrorCode errorCode, String technicalMessage) {
        this(errorCode, technicalMessage, null);
    }

    public ApiException(ApiErrorCode errorCode, String technicalMessage, Throwable cause) {
        super(technicalMessage != null ? technicalMessage : errorCode.name(), cause);
        this.errorCode = errorCode;
    }

    public ApiErrorCode getErrorCode() {
        return errorCode;
    }
}
