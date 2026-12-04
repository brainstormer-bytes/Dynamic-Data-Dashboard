package com.axlero.dashboard.Criteria_API.metric.cache;

import com.axlero.dashboard.Criteria_API.metric.dto.MetricPoint;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/**
 * Text format of a cached metric result: "v1;" + generatedAt epoch millis + ";" + points, each point
 * base64url(label) ":" number, joined by commas. Labels are table data, so they are base64-encoded and can never break
 * the format. decode() returns empty for anything that is not exactly this format (a corrupt or foreign value is a
 * cache miss, never an error and never trusted).
 */
public final class MetricResultCodec {

    public record Cached(long generatedAtMillis, List<MetricPoint> points) {
    }

    private MetricResultCodec() {
    }

    public static String encode(long generatedAtMillis, List<MetricPoint> points) {
        StringBuilder sb = new StringBuilder("v1;").append(generatedAtMillis).append(';');
        for (int i = 0; i < points.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            MetricPoint point = points.get(i);
            sb.append(Base64.getUrlEncoder().withoutPadding().encodeToString(point.label().getBytes(StandardCharsets.UTF_8)))
                    .append(':').append(point.value().toPlainString());
        }
        return sb.toString();
    }

    public static Optional<Cached> decode(String text) {
        try {
            if (text == null || !text.startsWith("v1;")) {
                return Optional.empty();
            }
            int second = text.indexOf(';', 3);
            if (second < 0) {
                return Optional.empty();
            }
            long millis = Long.parseLong(text.substring(3, second));
            String body = text.substring(second + 1);
            List<MetricPoint> points = new ArrayList<>();
            if (!body.isEmpty()) {
                for (String part : body.split(",", -1)) {
                    int colon = part.indexOf(':');
                    if (colon < 0) {
                        return Optional.empty();
                    }
                    String label = new String(Base64.getUrlDecoder().decode(part.substring(0, colon)), StandardCharsets.UTF_8);
                    points.add(new MetricPoint(label, new BigDecimal(part.substring(colon + 1))));
                }
            }
            return Optional.of(new Cached(millis, List.copyOf(points)));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
