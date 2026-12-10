package com.manaroute.identity;

import java.nio.charset.StandardCharsets;

import com.manaroute.common.api.ApiFailure;
import com.manaroute.vehicle.RegistrationNumberNormalizer;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Email;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
class IdentityInput {

    private final JdbcTemplate jdbc;
    private final Validator validator;
    private final RegistrationNumberNormalizer registrations;

    IdentityInput(JdbcTemplate jdbc, Validator validator, RegistrationNumberNormalizer registrations) {
        this.jdbc = jdbc;
        this.validator = validator;
        this.registrations = registrations;
    }

    String email(String input) {
        requireText(input, 1024, false);
        String normalized = jdbc.queryForObject("SELECT lower(btrim(?, E' \\t\\n\\r\\f\\013'))",
                String.class, input);
        requireText(normalized, 254, false);
        if (!validator.validateValue(EmailField.class, "email", normalized).isEmpty()) {
            throw ApiFailure.validation();
        }
        return normalized;
    }

    String registrationNumber(String input) {
        return registrations.normalize(input);
    }

    static void fullName(String input) {
        requireText(input, 100, false);
    }

    static void phone(String input) {
        if (input != null) {
            requireText(input, 32, true);
        }
    }

    static void password(String input) {
        if (input == null || input.codePointCount(0, input.length()) < 8
                || input.length() > 72 || !StandardCharsets.UTF_8.newEncoder().canEncode(input)
                || input.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiFailure.validation();
        }
    }

    private static void requireText(String input, int maximum, boolean allowBlank) {
        if (input == null || input.codePointCount(0, input.length()) > maximum
                || (!allowBlank && input.isBlank()) || input.indexOf(0) >= 0
                || !StandardCharsets.UTF_8.newEncoder().canEncode(input)) {
            throw ApiFailure.validation();
        }
    }

    private record EmailField(@Email String email) {
    }
}
