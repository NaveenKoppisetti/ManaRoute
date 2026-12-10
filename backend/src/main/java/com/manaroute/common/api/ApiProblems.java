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
        return create(status, description);
    }

    public static ProblemDetail forCode(HttpStatusCode status, String code) {
        return switch (code) {
            case "INVALID_CREDENTIALS" -> create(status, new Description(code, "The email or password is incorrect."));
            case "INVALID_TOKEN" -> create(status, new Description(code, "The bearer token is invalid."));
            case "TOKEN_EXPIRED" -> create(status, new Description(code, "The bearer token has expired."));
            case "DRIVER_NOT_APPROVED" -> create(status, new Description(code, "Driver approval is required."));
            case "STALE_ADMIN_REVIEW" -> create(status, new Description(code, "Refresh the resource before reviewing it."));
            case "INVALID_DRIVER_APPROVAL_TRANSITION" ->
                    create(status, new Description(code, "The requested driver approval transition is not allowed."));
            case "INVALID_VEHICLE_VERIFICATION_TRANSITION" ->
                    create(status, new Description(code, "The requested vehicle verification transition is not allowed."));
            case "EMAIL_ALREADY_EXISTS" -> create(status, new Description(code, "The email is already registered."));
            case "VEHICLE_ALREADY_EXISTS" -> create(status, new Description(code, "The vehicle is already registered."));
            case "INVALID_STOP_SEQUENCE" -> create(status, new Description(code, "The ordered route stops are invalid."));
            case "LOCATION_ALREADY_EXISTS" -> create(status, new Description(code, "The location code is already in use."));
            case "ACTIVE_ROUTE_CONFLICT" -> create(status, new Description(code, "The route family or active version conflicts."));
            case "LOCATION_INACTIVE" -> create(status, new Description(code, "A referenced location is inactive."));
            case "LOCATION_GEOMETRY_CONFLICT" -> create(status, new Description(code, "The location is referenced by a route."));
            case "RETRYABLE_TRANSACTION" -> create(status, new Description(code, "Retry the operation."));
            default -> forStatus(status);
        };
    }

    private static ProblemDetail create(HttpStatusCode status, Description description) {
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
