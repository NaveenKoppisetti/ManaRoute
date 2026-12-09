package com.manaroute.identity;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;

import com.manaroute.common.api.ApiFailure;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class AuthRateLimiter {

    private final Bucket loginIp;
    private final Bucket loginAccount;
    private final Bucket registrationIp;
    private final Bucket registrationAccount;

    AuthRateLimiter(Clock clock,
                    @Value("${manaroute.throttle.max-keys-per-bucket}") int maximumKeys,
                    @Value("${manaroute.throttle.login-ip-limit}") int loginIpLimit,
                    @Value("${manaroute.throttle.login-account-limit}") int loginAccountLimit,
                    @Value("${manaroute.throttle.login-window}") Duration loginWindow,
                    @Value("${manaroute.throttle.registration-ip-limit}") int registrationIpLimit,
                    @Value("${manaroute.throttle.registration-account-limit}") int registrationAccountLimit,
                    @Value("${manaroute.throttle.registration-window}") Duration registrationWindow) {
        loginIp = new Bucket(clock, loginIpLimit, loginWindow, maximumKeys);
        loginAccount = new Bucket(clock, loginAccountLimit, loginWindow, maximumKeys);
        registrationIp = new Bucket(clock, registrationIpLimit, registrationWindow, maximumKeys);
        registrationAccount = new Bucket(clock, registrationAccountLimit, registrationWindow, maximumKeys);
    }

    void checkIp(boolean registration, String clientIp) {
        (registration ? registrationIp : loginIp).check(clientIp);
    }

    void checkAccount(boolean registration, String normalizedEmail) {
        (registration ? registrationAccount : loginAccount).check(digest(normalizedEmail));
    }

    private static String digest(String value) {
        try {
            var sha256 = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha256.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("The Java runtime must support SHA-256.", exception);
        }
    }

    static final class Bucket {

        private final Clock clock;
        private final int limit;
        private final Duration window;
        private final int maximumKeys;
        private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();
        private Instant lastCheck = Instant.MIN;

        Bucket(Clock clock, int limit, Duration window, int maximumKeys) {
            if (limit <= 0 || window.compareTo(Duration.ofSeconds(1)) < 0 || maximumKeys <= 0) {
                throw new IllegalArgumentException("Invalid authentication rate-limit configuration.");
            }
            this.clock = clock;
            this.limit = limit;
            this.window = window;
            this.maximumKeys = maximumKeys;
        }

        synchronized void check(String key) {
            Instant now = clock.instant();
            if (now.isBefore(lastCheck)) {
                now = lastCheck;
            }
            lastCheck = now;
            while (!entries.isEmpty() && !entries.firstEntry().getValue().expiresAt().isAfter(now)) {
                entries.pollFirstEntry();
            }

            var entry = entries.get(key);
            if (entry == null) {
                if (entries.size() == maximumKeys) {
                    throw retry(now, entries.firstEntry().getValue().expiresAt());
                }
                entries.put(key, new Entry(now.plus(window), 1));
            } else if (entry.count() >= limit) {
                throw retry(now, entry.expiresAt());
            } else {
                entries.put(key, new Entry(entry.expiresAt(), entry.count() + 1));
            }
        }

        private static ApiFailure retry(Instant now, Instant expiresAt) {
            var remaining = Duration.between(now, expiresAt);
            return ApiFailure.rateLimited(remaining.toSeconds() + (remaining.getNano() == 0 ? 0 : 1));
        }

        private record Entry(Instant expiresAt, int count) {
        }
    }
}
