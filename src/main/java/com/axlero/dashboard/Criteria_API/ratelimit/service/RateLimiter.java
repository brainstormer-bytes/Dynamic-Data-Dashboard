package com.axlero.dashboard.Criteria_API.ratelimit.service;

import com.axlero.dashboard.Criteria_API.ratelimit.store.WindowCounterStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Rate limiter used by the filter (per IP / per user) and by the auth services (per e-mail).
 *
 * Normal mode: a shared FIXED-WINDOW counter in Redis ({@link WindowCounterStore}): the window starts at the first hit,
 * up to {@code capacity} hits are allowed inside it, further hits get Retry-After = the time left in the window.
 * The counter is advanced by one Lua script (INCR, and PEXPIRE on the first hit), so parallel requests, also from
 * several instances, can never read the same number.
 *
 * Fallback: when Redis is not configured or not reachable (store returns empty) the same call is answered by the
 * per-instance token bucket below, so a Redis outage never turns into "no limit at all" or into failed logins.
 * While it lasts the limit is per instance.
 */
@Component
public class RateLimiter {

    public record Decision(boolean allowed, long retryAfterSeconds) {
        static Decision permit() {
            return new Decision(true, 0);
        }
    }

    private record Bucket(double tokens, long lastNanos, long periodNanos) {
    }

    private static final int PURGE_MASK = 1023;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();
    private final boolean enabled;
    private final WindowCounterStore store;   // null = in-memory only

    @Autowired
    public RateLimiter(@Value("${app.rate-limit.enabled}") boolean enabled, ObjectProvider<WindowCounterStore> store) {
        this(enabled, store.getIfAvailable());
    }

    /** In-memory only (unit tests, or Redis switched off). */
    public RateLimiter(boolean enabled) {
        this(enabled, (WindowCounterStore) null);
    }

    public RateLimiter(boolean enabled, WindowCounterStore store) {
        this.enabled = enabled;
        this.store = store;
    }

    /** Counts one hit and says whether it is allowed. */
    public Decision tryConsume(String key, int capacity, Duration period) {
        if (!enabled) {
            return Decision.permit();
        }
        if (store != null) {
            Optional<WindowCounterStore.Window> window = store.hit(key, period);
            if (window.isPresent()) {
                return window.get().count() <= capacity ? Decision.permit() : denied(window.get().ttlMillis());
            }
        }
        return evaluate(key, capacity, period, true);
    }

    /** Like tryConsume but does not count (used to check the failed-login throttle before trying the password). */
    public Decision peek(String key, int capacity, Duration period) {
        if (!enabled) {
            return Decision.permit();
        }
        if (store != null) {
            Optional<WindowCounterStore.Window> window = store.peek(key);
            if (window.isPresent()) {
                return window.get().count() < capacity ? Decision.permit() : denied(window.get().ttlMillis());
            }
        }
        return evaluate(key, capacity, period, false);
    }

    public void reset(String key) {
        if (store != null) {
            store.delete(key);
        }
        buckets.remove(key);
    }

    private static Decision denied(long ttlMillis) {
        return new Decision(false, Math.max(1, (ttlMillis + 999) / 1000));
    }

    // ------------------------------------------------------------ per-instance fallback (token bucket)

    private Decision evaluate(String key, int capacity, Duration refillPeriod, boolean consume) {
        purgeSometimes();
        Decision[] result = new Decision[1];
        buckets.compute(key, (k, old) -> {
            if (old == null && !consume) {
                result[0] = Decision.permit();
                return null;
            }
            long now = System.nanoTime();
            long periodNanos = refillPeriod.toNanos();
            double ratePerNano = capacity / (double) periodNanos;
            double tokens = old == null
                    ? capacity
                    : Math.min(capacity, old.tokens() + (now - old.lastNanos()) * ratePerNano);
            if (tokens >= 1.0) {
                result[0] = Decision.permit();
                return new Bucket(consume ? tokens - 1.0 : tokens, now, periodNanos);
            }
            long waitSeconds = (long) Math.ceil((1.0 - tokens) / ratePerNano / 1_000_000_000d);
            result[0] = new Decision(false, Math.max(1, waitSeconds));
            return new Bucket(tokens, now, periodNanos);
        });
        return result[0];
    }

    private void purgeSometimes() {
        if ((calls.incrementAndGet() & PURGE_MASK) != 0) {
            return;
        }
        long now = System.nanoTime();
        buckets.entrySet().removeIf(e -> now - e.getValue().lastNanos() >= e.getValue().periodNanos());
    }
}
