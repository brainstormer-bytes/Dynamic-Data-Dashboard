package com.axlero.dashboard.Criteria_API.datetime;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** ISO-8601 UTC text with a Z and no fraction, as in the contract (2026-11-20T10:15:30Z). */
public final class DateTimeFormat {

    private DateTimeFormat() {
    }

    public static String of(Instant instant) {
        return instant == null ? null : instant.truncatedTo(ChronoUnit.SECONDS).toString();
    }
}
