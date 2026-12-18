package com.unitbv.myquiz.iam.exceptions;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.iam.exception.ApiException;

/** Signals a known business conflict, such as a duplicate IAM name. */
public class ConflictException extends ApiException {
    public ConflictException(String message) {
        super(ApiErrorCode.CONFLICT, message);
    }
}
