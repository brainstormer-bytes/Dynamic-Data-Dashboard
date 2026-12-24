package com.axlero.dashboard.Criteria_API.ratelimit.store;

import java.time.Duration;
import java.util.Optional;

/**
 * A shared fixed-window counter (Redis in production). An empty Optional means "store unavailable": the caller then
 * falls back to its own per-instance limiter instead of failing the request.
 */
public interface WindowCounterStore {

    /** count = hits in the current window including this one; ttlMillis = time left in the window. */
    record Window(long count, long ttlMillis) {
    }

    /** Atomically count one hit; the window starts at the first hit. */
    Optional<Window> hit(String key, Duration window);

    /** The current count without counting (count 0 when there is no window). */
    Optional<Window> peek(String key);

    /** Forget the counter. Returns false when the store was unavailable. */
    boolean delete(String key);
}
