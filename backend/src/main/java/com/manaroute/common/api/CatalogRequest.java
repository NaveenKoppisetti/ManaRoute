package com.manaroute.common.api;

import java.util.function.Supplier;

import com.manaroute.identity.CurrentAccountAuthentication.Principal;
import com.manaroute.user.UserRole;
import org.springframework.util.MultiValueMap;

public final class CatalogRequest {

    private CatalogRequest() {
    }

    public static boolean isAdministrator(Principal principal) {
        return principal != null && principal.role() == UserRole.ADMIN;
    }

    public static boolean includeInactive(MultiValueMap<String, String> query, Principal principal) {
        if (!query.containsKey("includeInactive")) {
            return false;
        }
        if (!isAdministrator(principal)) {
            throw ApiFailure.accessDenied();
        }
        return switch (query.getFirst("includeInactive")) {
            case "true" -> true;
            case "false" -> false;
            case null, default -> throw ApiFailure.validation();
        };
    }

    public static void noQuery(MultiValueMap<String, String> query) {
        if (!query.isEmpty()) {
            throw ApiFailure.validation();
        }
    }

    public static <T> T required(T value) {
        if (value == null) {
            throw ApiFailure.validation();
        }
        return value;
    }

    public static <T> T validate(Supplier<T> input) {
        try {
            return input.get();
        } catch (IllegalArgumentException invalid) {
            throw ApiFailure.validation();
        }
    }
}
