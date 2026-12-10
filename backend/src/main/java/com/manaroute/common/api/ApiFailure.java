package com.manaroute.common.api;

import org.springframework.http.HttpStatus;

public final class ApiFailure extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final Long retryAfter;

    public ApiFailure(HttpStatus status, String code) {
        this(status, code, null);
    }

    private ApiFailure(HttpStatus status, String code, Long retryAfter) {
        super(code);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    public static ApiFailure validation() {
        return new ApiFailure(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
    }

    public static ApiFailure notFound() {
        return new ApiFailure(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND");
    }

    public static ApiFailure accessDenied() {
        return new ApiFailure(HttpStatus.FORBIDDEN, "ACCESS_DENIED");
    }

    public static ApiFailure rateLimited(long retryAfter) {
        return new ApiFailure(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED", retryAfter);
    }

    HttpStatus status() {
        return status;
    }

    String code() {
        return code;
    }

    Long retryAfter() {
        return retryAfter;
    }
}
