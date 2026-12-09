package com.manaroute.identity;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import com.manaroute.common.api.ApiFailure;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthRateLimiterTest {

    @Test
    void resetsExpiredBucketsAndFailsClosedAtTheStateBound() {
        var clock = new MutableClock();
        var bucket = new AuthRateLimiter.Bucket(clock, 2, Duration.ofMinutes(5), 2);
        bucket.check("one");
        bucket.check("one");
        assertThatThrownBy(() -> bucket.check("one")).isInstanceOf(ApiFailure.class);
        bucket.check("two");
        assertThatThrownBy(() -> bucket.check("three")).isInstanceOf(ApiFailure.class);
        bucket.check("two");
        clock.current = clock.current.plusSeconds(299);
        assertThatThrownBy(() -> bucket.check("three")).isInstanceOf(ApiFailure.class);
        clock.current = clock.current.plusSeconds(1);
        bucket.check("three");
        bucket.check("one");
        assertThatThrownBy(() -> bucket.check("four")).isInstanceOf(ApiFailure.class);
    }

    @Test
    void backwardClockMovementDoesNotResetOrShortenActiveQuotas() {
        var clock = new MutableClock();
        var bucket = new AuthRateLimiter.Bucket(clock, 1, Duration.ofMinutes(5), 2);
        bucket.check("first");

        clock.current = Instant.EPOCH.plusSeconds(200);
        assertThatThrownBy(() -> bucket.check("first")).isInstanceOf(ApiFailure.class);
        clock.current = Instant.EPOCH.plusSeconds(50);
        assertThatThrownBy(() -> bucket.check("first")).isInstanceOf(ApiFailure.class);
        bucket.check("second");

        clock.current = Instant.EPOCH.plusSeconds(299);
        assertThatThrownBy(() -> bucket.check("first")).isInstanceOf(ApiFailure.class);
        clock.current = Instant.EPOCH.plusSeconds(300);
        bucket.check("first");

        clock.current = Instant.EPOCH.plusSeconds(499);
        assertThatThrownBy(() -> bucket.check("second")).isInstanceOf(ApiFailure.class);
        clock.current = Instant.EPOCH.plusSeconds(500);
        bucket.check("second");
    }

    @Test
    void serializesConcurrentAttemptsAgainstTheSameBucket() throws Exception {
        var start = new CountDownLatch(1);
        var bucket = new AuthRateLimiter.Bucket(new MutableClock(), 5, Duration.ofMinutes(5), 10);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = IntStream.range(0, 30).mapToObj(count -> executor.submit((Callable<Boolean>) () -> {
                start.await();
                try {
                    bucket.check("same");
                    return true;
                } catch (ApiFailure failure) {
                    return false;
                }
            })).toList();
            start.countDown();
            int allowed = 0;
            for (var task : tasks) {
                if (task.get(5, TimeUnit.SECONDS)) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(5);
        }
    }

    private static final class MutableClock extends Clock {

        private Instant current = Instant.EPOCH;

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(current, zone);
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
