package com.unitbv.myquiz.auth.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;

/** Maps an IAM client failure without exposing the remote response body. */
public final class RemoteErrorMapper {
    private RemoteErrorMapper() {
    }

    public static ApiException map(String operation, RestClientException exception) {
        if (exception instanceof HttpStatusCodeException statusException) {
            int status = statusException.getStatusCode().value();
            ApiErrorCode code = switch (status) {
                case 400 -> ApiErrorCode.VALIDATION_FAILED;
                case 401 -> ApiErrorCode.AUTHENTICATION_REQUIRED;
                case 403 -> ApiErrorCode.ACCESS_DENIED;
                case 404 -> ApiErrorCode.RESOURCE_NOT_FOUND;
                case 409 -> ApiErrorCode.CONFLICT;
                default -> ApiErrorCode.DEPENDENCY_UNAVAILABLE;
            };
            String technicalMessage = operation + " returned remote status " + status;
            return code == ApiErrorCode.DEPENDENCY_UNAVAILABLE
                    ? new DependencyUnavailableException(technicalMessage, exception)
                    : new ApiException(code, technicalMessage, exception);
        }
        return new DependencyUnavailableException(operation + " request failed", exception);
    }
}
