package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

/** Indicates that a required remote service cannot currently fulfil a request. */
public class DependencyUnavailableException extends ApiException {

    public DependencyUnavailableException(String technicalMessage, Throwable cause) {
        super(ApiErrorCode.DEPENDENCY_UNAVAILABLE, technicalMessage, cause);
    }
}
