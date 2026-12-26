package com.axlero.dashboard.Criteria_API.ratelimit.store;

import com.axlero.dashboard.Criteria_API.metric.cache.CacheKeys;
import com.axlero.dashboard.Criteria_API.metric.cache.RedisBreakers;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * Fixed-window counters in Redis, advanced by Lua scripts so every step is atomic on the server: INCR, and PEXPIRE only on
 * the first hit (or when a key has lost its TTL, so a counter can never become a permanent block). Keys are hashed, so no
 * e-mail address or IP is stored in Redis. Any Redis failure, or an OPEN circuit breaker, returns empty and the RateLimiter
 * answers from its per-instance fallback.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true", matchIfMissing = true)
public class RedisRateLimitStore implements WindowCounterStore {

    private static final String HIT_LUA = """
            local count = redis.call('INCR', KEYS[1])
            local ttl = redis.call('PTTL', KEYS[1])
            if count == 1 or ttl < 0 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
              ttl = tonumber(ARGV[1])
            end
            return {count, ttl}
            """;

    private static final String PEEK_LUA = """
            local c = redis.call('GET', KEYS[1])
            if not c then return {0, 0} end
            return {tonumber(c), redis.call('PTTL', KEYS[1])}
            """;

    private final StringRedisTemplate redis;
    private final CircuitBreaker breaker = RedisBreakers.create("redis-limiter");
    private final DefaultRedisScript<List> hitScript = new DefaultRedisScript<>(HIT_LUA, List.class);
    private final DefaultRedisScript<List> peekScript = new DefaultRedisScript<>(PEEK_LUA, List.class);

    public RedisRateLimitStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<Window> hit(String key, Duration window) {
        try {
            List<?> result = breaker.executeSupplier(
                    () -> redis.execute(hitScript, List.of(CacheKeys.limiterKey(key)), String.valueOf(window.toMillis())));
            return Optional.of(toWindow(result));
        } catch (RuntimeException e) {
            log.warn("Redis rate limiter unavailable, using the per-instance limiter ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public Optional<Window> peek(String key) {
        try {
            List<?> result = breaker.executeSupplier(
                    () -> redis.execute(peekScript, List.of(CacheKeys.limiterKey(key))));
            return Optional.of(toWindow(result));
        } catch (RuntimeException e) {
            log.warn("Redis rate limiter unavailable, using the per-instance limiter ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    @Override
    public boolean delete(String key) {
        try {
            breaker.executeSupplier(() -> redis.delete(CacheKeys.limiterKey(key)));
            return true;
        } catch (RuntimeException e) {
            log.warn("Redis rate limiter unavailable, could not reset a counter ({})", e.getClass().getSimpleName());
            return false;
        }
    }

    private static Window toWindow(List<?> result) {
        return new Window(((Number) result.get(0)).longValue(), ((Number) result.get(1)).longValue());
    }
}
