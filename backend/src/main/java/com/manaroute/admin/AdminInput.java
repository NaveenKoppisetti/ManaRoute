package com.manaroute.admin;

import java.util.Set;
import java.util.regex.Pattern;

import com.manaroute.audit.AuditReason;
import com.manaroute.common.api.ApiFailure;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.util.MultiValueMap;

public final class AdminInput {

    private static final Pattern DECIMAL = Pattern.compile("[0-9]{1,19}");
    private static final String MAXIMUM = Long.toString(Long.MAX_VALUE);

    private AdminInput() {
    }

    public static long id(String value) {
        long id = revision(value);
        if (id == 0) {
            throw ApiFailure.validation();
        }
        return id;
    }

    public static long revision(String value) {
        if (value == null || !DECIMAL.matcher(value).matches()
                || (value.length() > 1 && value.charAt(0) == '0')
                || (value.length() == MAXIMUM.length() && value.compareTo(MAXIMUM) > 0)) {
            throw ApiFailure.validation();
        }
        return Long.parseLong(value);
    }

    public static void requireCurrentRevision(long expected, long current) {
        if (expected != current) {
            throw new ApiFailure(HttpStatus.CONFLICT, "STALE_ADMIN_REVIEW");
        }
    }

    public static String reason(String value) {
        if (!AuditReason.isValid(value)) {
            throw ApiFailure.validation();
        }
        return value;
    }

    public static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        if (value == null) {
            throw ApiFailure.validation();
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException invalid) {
            throw ApiFailure.validation();
        }
    }

    public static PageRequest page(MultiValueMap<String, String> query, Set<String> filters) {
        query.forEach((key, values) -> {
            if (values.size() != 1 || (!filters.contains(key) && !"page".equals(key) && !"size".equals(key))) {
                throw ApiFailure.validation();
            }
        });
        long page = query.containsKey("page") ? pageValue(query.getFirst("page")) : 0;
        long size = query.containsKey("size") ? pageValue(query.getFirst("size")) : 20;
        if (size < 1 || size > 100 || page > Integer.MAX_VALUE / size) {
            throw ApiFailure.validation();
        }
        return PageRequest.of((int) page, (int) size, Sort.by("id"));
    }

    private static long pageValue(String value) {
        if (value == null || !DECIMAL.matcher(value).matches()) {
            throw ApiFailure.validation();
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException invalid) {
            throw ApiFailure.validation();
        }
    }
}
