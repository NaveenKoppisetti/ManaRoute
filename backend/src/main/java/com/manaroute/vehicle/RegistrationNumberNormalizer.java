package com.manaroute.vehicle;

import java.nio.charset.StandardCharsets;

import com.manaroute.common.api.ApiFailure;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class RegistrationNumberNormalizer {

    private final JdbcTemplate jdbc;

    RegistrationNumberNormalizer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String normalize(String registrationNumber) {
        requireText(registrationNumber, 1024);
        String normalized = jdbc.queryForObject("SELECT upper(btrim(?, E' \\t\\n\\r\\f\\013'))",
                String.class, registrationNumber);
        requireText(normalized, 32);
        return normalized;
    }

    private static void requireText(String text, int limit) {
        if (text == null || text.codePointCount(0, text.length()) > limit || text.isBlank()
                || text.indexOf(0) >= 0 || !StandardCharsets.UTF_8.newEncoder().canEncode(text)) {
            throw ApiFailure.validation();
        }
    }
}
