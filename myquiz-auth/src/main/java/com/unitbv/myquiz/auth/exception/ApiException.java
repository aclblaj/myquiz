package com.unitbv.myquiz.auth.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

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
