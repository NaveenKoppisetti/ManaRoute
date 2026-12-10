package com.manaroute.audit;

import java.nio.charset.StandardCharsets;

public final class AuditReason {

    private AuditReason() {
    }

    public static boolean isValid(String reason) {
        return reason != null && reason.length() <= 600 && !reason.isBlank()
                && reason.codePointCount(0, reason.length()) <= 300 && reason.indexOf(0) < 0
                && StandardCharsets.UTF_8.newEncoder().canEncode(reason);
    }
}
