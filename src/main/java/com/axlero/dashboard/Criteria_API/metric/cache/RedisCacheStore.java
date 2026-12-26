package com.axlero.dashboard.Criteria_API.metric.cache;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Redis behind a circuit breaker. Present unless app.redis.enabled=false. */
@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true", matchIfMissing = true)
public class RedisCacheStore implements RemoteCache {

    private final StringRedisTemplate redis;
    private final CircuitBreaker breaker = RedisBreakers.create("redis-cache");

    public RedisCacheStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<String> get(String key) {
        return breaker.executeSupplier(() -> Optional.ofNullable(redis.opsForValue().get(key)));
    }

    @Override
    public void put(String key, String value, Duration ttl) {
        breaker.executeRunnable(() -> redis.opsForValue().set(key, value, ttl));
    }

    @Override
    public void evictByPrefix(String prefix) {
        breaker.executeRunnable(() -> {
            ScanOptions options = ScanOptions.scanOptions().match(prefix + "*").count(200).build();
            List<String> keys = new ArrayList<>();
            try (Cursor<String> cursor = redis.scan(options)) {
                cursor.forEachRemaining(keys::add);
            }
            if (!keys.isEmpty()) {
                redis.delete(keys);
            }
        });
    }

    public CircuitBreaker.State state() {
        return breaker.getState();
    }
}
