package com.axlero.dashboard.Criteria_API.metric.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Metric result cache: Redis (shared, TTL 10 minutes) with a per-instance Caffeine cache as the fallback while Redis cannot
 * be used (not configured, failing, or the circuit breaker is OPEN).
 *
 * - Redis healthy: only Redis is read and written; a miss is a miss.
 * - Redis unusable: reads and writes go to Caffeine. Its entries expire after the same 10 minutes and the cache holds at most
 *   1000 of them, so what an instance serves from it is never older than the normal TTL. Because it is per instance, two
 *   instances may briefly show different (but both recent) numbers during an outage.
 * The caller marks a result "cached" whenever get() returns a value, from either store.
 */
@Slf4j
@Component
public class MetricCache {

    public static final Duration TTL = Duration.ofMinutes(10);
    private static final long LOCAL_MAX_ENTRIES = 1000;

    private final RemoteCache remote;   // null = Redis switched off
    private final Cache<String, String> local = Caffeine.newBuilder()
            .maximumSize(LOCAL_MAX_ENTRIES)
            .expireAfterWrite(TTL)
            .build();

    @Autowired
    public MetricCache(ObjectProvider<RedisCacheStore> redis) {
        this(redis.getIfAvailable());
    }

    public MetricCache(RemoteCache remote) {
        this.remote = remote;
    }

    public Optional<String> get(String key) {
        if (remote != null) {
            try {
                return remote.get(key);
            } catch (RuntimeException e) {
                log.warn("Redis cache unavailable, using the local fallback ({})", e.getClass().getSimpleName());
            }
        }
        return Optional.ofNullable(local.getIfPresent(key));
    }

    public void put(String key, String value) {
        if (remote != null) {
            try {
                remote.put(key, value, TTL);
                return;
            } catch (RuntimeException e) {
                log.warn("Redis cache unavailable, storing locally ({})", e.getClass().getSimpleName());
            }
        }
        local.put(key, value);
    }

    /** Clears cached metric results for one workspace dataset from both Redis (if enabled) and local fallback. */
    public void evictDataset(Long workspaceId, String datasetKey) {
        String prefix = CacheKeys.metricPrefix(workspaceId, datasetKey);
        local.asMap().keySet().removeIf(k -> k.startsWith(prefix));
        if (remote != null) {
            try {
                remote.evictByPrefix(prefix);
            } catch (RuntimeException e) {
                log.warn("Redis cache unavailable during eviction ({})", e.getClass().getSimpleName());
            }
        }
    }
}
