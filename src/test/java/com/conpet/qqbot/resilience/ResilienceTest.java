package com.conpet.qqbot.resilience;

import com.conpet.qqbot.support.MutableClock;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResilienceTest {
    @Test
    void rateLimiterRejectsBurstAboveCapacity() {
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter();
        assertTrue(limiter.tryAcquire("group", 2));
        assertTrue(limiter.tryAcquire("group", 2));
        assertFalse(limiter.tryAcquire("group", 2));
    }

    @Test
    void circuitOpensAndAllowsHalfOpenProbeAfterTimeout() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);
        CircuitBreaker breaker = new CircuitBreaker(2, 60, clock);
        breaker.onFailure("model");
        breaker.onFailure("model");

        assertThrows(CircuitOpenException.class, () -> breaker.beforeRequest("model"));
        clock.advance(Duration.ofSeconds(61));
        breaker.beforeRequest("model");
        assertThrows(CircuitOpenException.class, () -> breaker.beforeRequest("model"));

        breaker.onSuccess("model");
        assertEquals("CLOSED", breaker.status("model"));
    }
}
