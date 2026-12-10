package com.manaroute.common.api;

import java.util.List;

import jakarta.persistence.PersistenceException;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers,
                                                             HttpStatusCode status, WebRequest request) {
        var problem = ApiProblems.forStatus(status);
        if (status.is5xxServerError()) {
            log.error("Request failed (traceId={}, exceptionType={})",
                    problem.getProperties().get("traceId"), exception.getClass().getSimpleName());
        }
        var responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return super.handleExceptionInternal(exception, problem, responseHeaders, status, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(ApiFailure.class)
    ResponseEntity<Object> handleApiFailure(ApiFailure failure, WebRequest request) {
        var headers = new HttpHeaders();
        if (failure.retryAfter() != null) {
            headers.set(HttpHeaders.RETRY_AFTER, failure.retryAfter().toString());
        }
        if ("INVALID_TOKEN".equals(failure.code())) {
            headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\"");
        }
        return codedProblem(failure.status(), failure.code(), headers, request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleIntegrityViolation(DataIntegrityViolationException exception, WebRequest request) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException constraint
                    && "23505".equals(constraint.getSQLState())) {
                String name = constraint.getConstraintName();
                if ("uq_users_email".equals(name)) {
                    return codedProblem(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", new HttpHeaders(), request);
                }
                if ("uq_vehicles_registration".equals(name)) {
                    return codedProblem(HttpStatus.CONFLICT, "VEHICLE_ALREADY_EXISTS", new HttpHeaders(), request);
                }
                if ("uq_locations_code".equals(name)) {
                    return codedProblem(HttpStatus.CONFLICT, "LOCATION_ALREADY_EXISTS", new HttpHeaders(), request);
                }
                if ("uq_routes_code_version".equals(name) || "idx_routes_active_family".equals(name)) {
                    return codedProblem(HttpStatus.CONFLICT, "ACTIVE_ROUTE_CONFLICT", new HttpHeaders(), request);
                }
            }
        }
        return handleUnexpected(exception, request);
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class, PersistenceException.class})
    ResponseEntity<Object> handleDatabaseFailure(RuntimeException exception, WebRequest request) {
        var failure = DatabaseFailure.classify(exception);
        if (failure == DatabaseFailure.RETRYABLE_TRANSACTION) {
            return codedProblem(failure.status(), failure.name(), new HttpHeaders(), request);
        }
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, failure.status(), request);
    }

    private ResponseEntity<Object> codedProblem(HttpStatus status, String code, HttpHeaders headers,
                                                 WebRequest request) {
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return createResponseEntity(ApiProblems.forCode(status, code), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers, HttpStatusCode status,
                                                           WebRequest request) {
        var responseHeaders = new HttpHeaders();
        responseHeaders.putAll(headers);
        responseHeaders.setCacheControl("no-store");
        responseHeaders.putIfAbsent(HttpHeaders.PRAGMA, List.of("no-cache"));
        responseHeaders.putIfAbsent(HttpHeaders.EXPIRES, List.of("0"));
        return super.createResponseEntity(body, responseHeaders, status, request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.FORBIDDEN, request);
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthentication(AuthenticationException exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.UNAUTHORIZED, request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }
}
