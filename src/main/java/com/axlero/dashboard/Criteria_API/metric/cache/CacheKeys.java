package com.axlero.dashboard.Criteria_API.metric.cache;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Cache and limiter keys. A metric key is "metrics:v1:" workspaceId ":" datasetKey ":" SHA-256(canonical query).
 * workspaceId is a number from the access check, datasetKey is the dataset's key from the database (and is hashed too if
 * it is ever not a plain [a-z0-9_] word), and everything the client chose goes through SHA-256. So nothing a user types can
 * become part of a key segment, and two workspaces can never share an entry.
 */
public final class CacheKeys {

    private static final Pattern PLAIN = Pattern.compile("^[a-z0-9_]{1,100}$");

    private CacheKeys() {
    }

    public static String metricKey(Long workspaceId, String datasetKey, String canonicalQuery) {
        return metricPrefix(workspaceId, datasetKey) + sha256Hex(canonicalQuery);
    }

    public static String metricPrefix(Long workspaceId, String datasetKey) {
        String dataset = PLAIN.matcher(datasetKey).matches() ? datasetKey : "h" + sha256Hex(datasetKey);
        return "metrics:v1:" + workspaceId + ":" + dataset + ":";
    }

    /** Limiter keys contain e-mail addresses and IPs; Redis only ever sees their hash. */
    public static String limiterKey(String key) {
        return "rl:" + sha256Hex(key);
    }

    public static String sha256Hex(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is required by the JVM spec", e);
        }
    }
}
