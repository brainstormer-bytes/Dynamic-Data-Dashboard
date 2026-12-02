package com.axlero.dashboard.Criteria_API.metric.cache;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

import java.time.Duration;

/**
 * Circuit breakers around Redis. CLOSED: calls go through. After 5 or more calls with at least half failing in the last 10,
 * the breaker is OPEN: calls fail at once (no waiting for a timeout) and callers use their fallback. After 15 seconds it is
 * HALF_OPEN: 3 trial calls; if they succeed it closes again, otherwise it opens again.
 */
public final class RedisBreakers {

    private RedisBreakers() {
    }

    public static CircuitBreaker create(String name) {
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .slidingWindowType(CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .failureRateThreshold(50f)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                .permittedNumberOfCallsInHalfOpenState(3)
                .build();
        return CircuitBreaker.of(name, config);
    }
}
