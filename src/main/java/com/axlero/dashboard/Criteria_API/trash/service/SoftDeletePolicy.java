package com.axlero.dashboard.Criteria_API.trash.service;

import java.time.Duration;
import java.time.Instant;

/**
 * An item pending deletion can be restored or confirmed for 10 hours after it was deleted. Older rows count as
 * gone (404) even if the purge job has not removed them yet, so the 10-hour rule never depends on job timing.
 */
public final class SoftDeletePolicy {

    public static final Duration WINDOW = Duration.ofHours(10);

    private SoftDeletePolicy() {
    }

    /** deleted_at must be AFTER this instant for the item to be restorable. */
    public static Instant cutoff() {
        return Instant.now().minus(WINDOW);
    }
}
