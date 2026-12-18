package com.unitbv.myquiz.iam.exceptions;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.iam.exception.ApiException;

/** Signals invalid request data before persistence is attempted. */
public class InvalidRequestException extends ApiException {
    public InvalidRequestException(String message) {
        super(ApiErrorCode.INVALID_ARGUMENT, message);
    }
}
