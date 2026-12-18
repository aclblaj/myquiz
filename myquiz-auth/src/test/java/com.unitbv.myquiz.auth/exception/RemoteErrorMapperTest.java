package com.unitbv.myquiz.auth.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RemoteErrorMapperTest {
    @Test
    void keepsKnownRemoteConflictCode() {
        var exception = HttpClientErrorException.create(
                HttpStatus.CONFLICT, "Conflict", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);

        assertEquals(ApiErrorCode.CONFLICT, RemoteErrorMapper.map("IAM create", exception).getErrorCode());
    }

    @Test
    void mapsNetworkFailureToDependencyUnavailable() {
        var mapped = RemoteErrorMapper.map("IAM lookup", new ResourceAccessException("connection refused"));

        assertEquals(ApiErrorCode.DEPENDENCY_UNAVAILABLE, mapped.getErrorCode());
    }
}
