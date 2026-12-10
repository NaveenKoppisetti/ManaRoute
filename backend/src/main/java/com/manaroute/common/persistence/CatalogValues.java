package com.manaroute.common.persistence;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

public final class CatalogValues {

    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,31}");
    private static final BigDecimal MAXIMUM_DISTANCE = new BigDecimal("999999.999");

    private CatalogValues() {
    }

    public static String canonicalCode(String code) {
        if (code == null || code.length() > 1024 || !StandardCharsets.US_ASCII.newEncoder().canEncode(code)) {
            throw new IllegalArgumentException("Catalog codes must use ASCII characters.");
        }
        // Only ASCII space and the five ASCII whitespace controls are trim characters.
        String canonical = code.replaceAll("^[ \\t\\n\\r\\f\\x0B]+|[ \\t\\n\\r\\f\\x0B]+$", "")
                .toUpperCase(Locale.ROOT);
        if (!CODE.matcher(canonical).matches()) {
            throw new IllegalArgumentException("Invalid catalog code.");
        }
        return canonical;
    }

    public static String requiredText(String value, String field) {
        if (value == null || value.isBlank() || value.codePointCount(0, value.length()) > 120
                || value.indexOf(0) >= 0 || !StandardCharsets.UTF_8.newEncoder().canEncode(value)) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        return value;
    }

    public static BigDecimal coordinate(BigDecimal value, BigDecimal limit, String field) {
        if (value != null && (value.scale() > 6 || value.abs().compareTo(limit) > 0)) {
            throw new IllegalArgumentException("Invalid " + field + ".");
        }
        return value;
    }

    public static BigDecimal distance(BigDecimal value) {
        if (value != null && (value.scale() > 3 || value.signum() < 0 || value.compareTo(MAXIMUM_DISTANCE) > 0)) {
            throw new IllegalArgumentException("Invalid planning distance.");
        }
        return value;
    }
}
