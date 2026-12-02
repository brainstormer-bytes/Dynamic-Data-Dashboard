package com.axlero.dashboard.Criteria_API.dto;

import java.math.BigDecimal;

/** One chart point (openapi MetricResult.points[]). */
public record MetricPoint(String label, BigDecimal value) {
}
