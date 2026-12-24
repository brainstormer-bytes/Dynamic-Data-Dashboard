package com.axlero.dashboard.Criteria_API.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Validates app.cors.allowed-origins at startup. Only explicit origins (scheme://host[:port], no path, no wildcard) are
 * accepted; an empty list or a "*" stops the application from starting instead of silently opening the API to every site.
 */
public final class CorsOrigins {

    private static final Pattern ORIGIN = Pattern.compile("^https?://[a-z0-9]([a-z0-9.-]*[a-z0-9])?(:[0-9]{1,5})?$");

    private CorsOrigins() {
    }

    public static List<String> validated(List<String> configured) {
        List<String> origins = new ArrayList<>();
        if (configured != null) {
            for (String raw : configured) {
                if (raw == null || raw.isBlank()) {
                    continue;
                }
                String origin = raw.trim().toLowerCase(Locale.ROOT);
                if (origin.contains("*") || !ORIGIN.matcher(origin).matches()) {
                    throw new IllegalStateException("app.cors.allowed-origins must list explicit origins such as "
                            + "https://dashboard.example.com (no wildcard, no path). Rejected: " + raw);
                }
                origins.add(origin);
            }
        }
        if (origins.isEmpty()) {
            throw new IllegalStateException("app.cors.allowed-origins must contain at least one origin");
        }
        return List.copyOf(origins);
    }
}
