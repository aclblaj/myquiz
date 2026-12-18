package com.unitbv.myquiz.auth.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

public class DependencyUnavailableException extends ApiException {
    public DependencyUnavailableException(String technicalMessage, Throwable cause) {
        super(ApiErrorCode.DEPENDENCY_UNAVAILABLE, technicalMessage, cause);
    }
}
