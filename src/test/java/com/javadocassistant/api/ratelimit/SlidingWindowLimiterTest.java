package com.javadocassistant.api.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class SlidingWindowLimiterTest {

    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-06T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MutableClock clock = new MutableClock();
    private final SlidingWindowLimiter limiter = new SlidingWindowLimiter(3, Duration.ofMinutes(1), clock);

    @Test
    void acceptsUpToTheLimitThenRefusesWithTheRemainingWait() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isTrue();
            clock.advance(Duration.ofSeconds(5));
        }

        var decision = limiter.tryAcquire("1.1.1.1");

        assertThat(decision.allowed()).isFalse();
        assertThat(decision.retryAfter()).isEqualTo(Duration.ofSeconds(45));
    }

    @Test
    void acceptsAgainOnceTheWindowHasPassed() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.1.1.1");
        }
        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isTrue();
    }

    @Test
    void eachAddressHasItsOwnBudget() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("1.1.1.1");
        }

        assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isFalse();
        assertThat(limiter.tryAcquire("2.2.2.2").allowed()).isTrue();
    }

    @Test
    void refusedRequestsAreNotCounted() {
        for (int i = 0; i < 10; i++) {
            limiter.tryAcquire("1.1.1.1");
        }
        clock.advance(Duration.ofMinutes(1));

        assertThat(limiter.tryAcquire("1.1.1.1").allowed()).isTrue();
    }

    @Test
    void rejectsInvalidSettings() {
        assertThatThrownBy(() -> new SlidingWindowLimiter(0, Duration.ofMinutes(1), clock))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
