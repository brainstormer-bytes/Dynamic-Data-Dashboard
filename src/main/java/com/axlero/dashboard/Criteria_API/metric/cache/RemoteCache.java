package com.axlero.dashboard.Criteria_API.metric.cache;

import java.time.Duration;
import java.util.Optional;

/** The shared (Redis) side of the metric cache. Both methods throw when the store cannot be used. */
public interface RemoteCache {

    Optional<String> get(String key);

    void put(String key, String value, Duration ttl);

    void evictByPrefix(String prefix);
}
