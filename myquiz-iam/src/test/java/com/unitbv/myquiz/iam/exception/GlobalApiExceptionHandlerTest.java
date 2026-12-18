package com.unitbv.myquiz.iam.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import com.unitbv.myquiz.iam.exceptions.UserAlreadyExistsException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.Locale;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class GlobalApiExceptionHandlerTest {
    private final GlobalApiExceptionHandler handler = handler();

    @Test
    void mapsUserConflictToPublicProblemDetail() {
        ResponseEntity<?> response = handler.handleApiException(
                new UserAlreadyExistsException("username is taken: secret-user"), request());

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.CONFLICT.name(), problem.getProperties().get("code"));
        assertNotEquals("username is taken: secret-user", problem.getDetail());
        assertFalse(problem.getDetail().contains("secret-user"));
    }

    @Test
    void mapsMissingUserToNotFoundWithoutTechnicalMessage() {
        ResponseEntity<?> response = handler.handleApiException(
                new ResourceNotFoundException("database table users is unavailable"), request());

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.RESOURCE_NOT_FOUND.name(), problem.getProperties().get("code"));
        assertFalse(problem.getDetail().contains("database table"));
    }

    @Test
    void keepsUnknownDataIntegrityFailureAsSafeInternalError() {
        ResponseEntity<?> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("unique constraint exposes secret-table"), request());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.INTERNAL_ERROR.name(), problem.getProperties().get("code"));
        assertFalse(problem.getDetail().contains("secret-table"));
    }

    @Test
    void mapsKnownPostgresRoleUniqueRaceToConflict() {
        SQLException postgresFailure = new SQLException(
                "duplicate key value violates unique constraint \"roles_name_key\"",
                "23505");

        ResponseEntity<?> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("insert failed", postgresFailure), request());

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.CONFLICT.name(), problem.getProperties().get("code"));
        assertFalse(problem.getDetail().contains("roles_name_key"));
    }

    @Test
    void mapsKnownPostgresPermissionUniqueRaceToConflict() {
        SQLException postgresFailure = new SQLException(
                "duplicate key value violates unique constraint \"permissions_name_key\"",
                "23505");

        ResponseEntity<?> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("insert failed", postgresFailure), request());

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.CONFLICT.name(), problem.getProperties().get("code"));
        assertFalse(problem.getDetail().contains("permissions_name_key"));
    }

    @Test
    void keepsUnknownPostgresUniqueConstraintAsInternalError() {
        SQLException postgresFailure = new SQLException(
                "duplicate key value violates unique constraint \"unclassified_key\"",
                "23505");

        ResponseEntity<?> response = handler.handleDataIntegrity(
                new DataIntegrityViolationException("insert failed", postgresFailure), request());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        var problem = (org.springframework.http.ProblemDetail) response.getBody();
        assertEquals(ApiErrorCode.INTERNAL_ERROR.name(), problem.getProperties().get("code"));
        assertFalse(problem.getDetail().contains("unclassified_key"));
    }

    private static GlobalApiExceptionHandler handler() {
        StaticMessageSource messages = new StaticMessageSource();
        for (ApiErrorCode code : ApiErrorCode.values()) {
            messages.addMessage(code.titleKey(), Locale.ENGLISH, code.name());
            messages.addMessage(code.detailKey(), Locale.ENGLISH, "Public detail for " + code.name());
        }
        return new GlobalApiExceptionHandler(new ProblemDetailFactory(new PublicErrorCatalog(messages)));
    }

    private static HttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/users/42");
        request.addPreferredLocale(Locale.ENGLISH);
        return request;
    }
}
