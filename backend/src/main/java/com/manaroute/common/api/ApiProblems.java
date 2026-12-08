package com.manaroute.common.api;

import java.net.URI;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

public final class ApiProblems {

    private ApiProblems() {
    }

    public static ProblemDetail forStatus(HttpStatusCode status) {
        var description = switch (status.value()) {
            case 401 -> new Description("AUTH_REQUIRED", "Authentication is required.");
            case 403 -> new Description("ACCESS_DENIED", "Access to this resource is denied.");
            case 404 -> new Description("RESOURCE_NOT_FOUND", "The requested resource was not found.");
            case 429 -> new Description("RATE_LIMIT_EXCEEDED", "Too many requests. Try again later.");
            case 503 -> new Description("TEMPORARILY_UNAVAILABLE", "The service is temporarily unavailable.");
            default -> status.is4xxClientError()
                    ? new Description("VALIDATION_FAILED", "The request could not be processed.")
                    : new Description("INTERNAL_ERROR", "An unexpected error occurred.");
        };
        String traceId = UUID.randomUUID().toString();
        var problem = ProblemDetail.forStatusAndDetail(status, description.detail());
        problem.setType(URI.create("urn:manaroute:problem:" + description.code().toLowerCase(Locale.ROOT)
                .replace('_', '-')));
        problem.setInstance(URI.create("urn:manaroute:request:" + traceId));
        problem.setProperty("code", description.code());
        problem.setProperty("traceId", traceId);
        return problem;
    }

    private record Description(String code, String detail) {
    }
}
