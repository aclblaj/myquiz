package com.unitbv.myquiz.app.web;

import com.unitbv.myquiz.app.exception.ApiException;
import com.unitbv.myquiz.error.contract.ApiErrorCode;

/**
 * Exception thrown when a requested resource is not found.
 */
public class ResourceNotFoundException extends ApiException {
    public ResourceNotFoundException(String message) {
        super(ApiErrorCode.RESOURCE_NOT_FOUND, message);
    }

    public ResourceNotFoundException(ApiErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}

