package com.unitbv.myquiz.iam.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

public class ResourceNotFoundException extends ApiException {
    public ResourceNotFoundException(String technicalMessage) {
        super(ApiErrorCode.RESOURCE_NOT_FOUND, technicalMessage);
    }
}
