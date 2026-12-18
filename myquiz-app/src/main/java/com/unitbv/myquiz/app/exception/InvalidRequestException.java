package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;

public class InvalidRequestException extends ApiException {
    public InvalidRequestException(String technicalMessage) {
        super(ApiErrorCode.INVALID_ARGUMENT, technicalMessage);
    }

    public InvalidRequestException(String technicalMessage, Throwable cause) {
        super(ApiErrorCode.INVALID_ARGUMENT, technicalMessage, cause);
    }
}
