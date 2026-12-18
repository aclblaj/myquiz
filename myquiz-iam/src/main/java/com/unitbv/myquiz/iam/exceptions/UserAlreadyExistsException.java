package com.unitbv.myquiz.iam.exceptions;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.iam.exception.ApiException;

public class UserAlreadyExistsException extends ApiException {
    public UserAlreadyExistsException(String message) {
        super(ApiErrorCode.CONFLICT, message);
    }
}
