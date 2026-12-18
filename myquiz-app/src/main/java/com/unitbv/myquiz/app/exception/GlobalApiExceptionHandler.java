package com.unitbv.myquiz.app.exception;

import com.unitbv.myquiz.error.contract.ApiErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import org.slf4j.MDC;

@RestControllerAdvice
public class GlobalApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalApiExceptionHandler.class);

    private final ProblemDetailFactory problemDetailFactory;

    public GlobalApiExceptionHandler(ProblemDetailFactory problemDetailFactory) {
        this.problemDetailFactory = problemDetailFactory;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException exception, HttpServletRequest request) {
        return problem(exception.getErrorCode(), request, exception);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpServletRequest request) {
        ProblemDetail problem = problemDetail(ApiErrorCode.VALIDATION_FAILED, request);
        exception.getBindingResult().getFieldErrors().forEach(error ->
                problemDetailFactory.addViolation(problem, error.getField(), error.getDefaultMessage()));
        exception.getBindingResult().getGlobalErrors().forEach(error ->
                problemDetailFactory.addViolation(problem, error.getObjectName(), error.getDefaultMessage()));
        return response(problem);
    }

    @ExceptionHandler({HandlerMethodValidationException.class, ConstraintViolationException.class})
    public ResponseEntity<ProblemDetail> handleValidation(Exception exception, HttpServletRequest request) {
        ProblemDetail problem = problemDetail(ApiErrorCode.VALIDATION_FAILED, request);
        if (exception instanceof ConstraintViolationException violations) {
            violations.getConstraintViolations().forEach(violation -> problemDetailFactory.addViolation(
                    problem, violation.getPropertyPath().toString(), violation.getMessage()));
        } else {
            problemDetailFactory.addViolation(problem, "request", "One or more values are invalid.");
        }
        logFailure(ApiErrorCode.VALIDATION_FAILED, request, exception);
        return response(problem);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ProblemDetail> handleMalformedRequest(Exception exception, HttpServletRequest request) {
        ProblemDetail problem = problemDetail(ApiErrorCode.VALIDATION_FAILED, request);
        if (exception instanceof MissingServletRequestParameterException missing) {
            problemDetailFactory.addViolation(problem, missing.getParameterName(), "Required parameter is missing.");
        } else if (exception instanceof MissingServletRequestPartException missing) {
            problemDetailFactory.addViolation(problem, missing.getRequestPartName(), "Required request part is missing.");
        } else if (exception instanceof MethodArgumentTypeMismatchException mismatch) {
            problemDetailFactory.addViolation(problem, mismatch.getName(), "Value has an invalid format.");
        } else {
            problemDetailFactory.addViolation(problem, "request", "Request body is missing or malformed.");
        }
        logFailure(ApiErrorCode.VALIDATION_FAILED, request, exception);
        return response(problem);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleUploadTooLarge(
            MaxUploadSizeExceededException exception, HttpServletRequest request) {
        return problem(ApiErrorCode.PAYLOAD_TOO_LARGE, request, exception);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(
            DataIntegrityViolationException exception, HttpServletRequest request) {
        // Unknown database violations are internal errors. Known uniqueness conflicts
        // should be converted to ApiException(CONFLICT) in the owning service later.
        return problem(ApiErrorCode.INTERNAL_ERROR, request, exception);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception exception, HttpServletRequest request) {
        return problem(ApiErrorCode.INTERNAL_ERROR, request, exception);
    }

    private ResponseEntity<ProblemDetail> problem(ApiErrorCode code, HttpServletRequest request, Exception exception) {
        logFailure(code, request, exception);
        return response(problemDetail(code, request));
    }

    private void logFailure(ApiErrorCode code, HttpServletRequest request, Exception exception) {
        log.error("API error code={} traceId={} path={}", code,
                MDC.get(RequestCorrelationFilter.MDC_KEY), request.getRequestURI(), exception);
    }

    private ProblemDetail problemDetail(ApiErrorCode code, HttpServletRequest request) {
        return problemDetailFactory.create(code, request, MDC.get(RequestCorrelationFilter.MDC_KEY));
    }

    private ResponseEntity<ProblemDetail> response(ProblemDetail problem) {
        return ResponseEntity.status(HttpStatus.valueOf(problem.getStatus()))
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(problem);
    }
}
