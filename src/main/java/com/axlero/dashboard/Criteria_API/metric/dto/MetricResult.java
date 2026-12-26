package com.axlero.dashboard.Criteria_API.metric.dto;

import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;

import java.util.List;

/**
 * Contract: openapi MetricResult. cached is true when the answer came from Redis, or from the local Caffeine fallback
 * while Redis is down. generatedAt is when the numbers were computed (for a cached answer, the original time).
 */
public record MetricResult(String datasetKey, String metricField, Aggregation aggregation, String groupByField,
                           List<MetricPoint> points, boolean cached, String generatedAt) {

    public MetricResult withCached(boolean newCached) {
        return new MetricResult(datasetKey, metricField, aggregation, groupByField, points, newCached, generatedAt);
    }
}
