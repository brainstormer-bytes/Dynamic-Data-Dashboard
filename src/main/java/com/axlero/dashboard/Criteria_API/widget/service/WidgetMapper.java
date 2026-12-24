package com.axlero.dashboard.Criteria_API.widget.service;

import com.axlero.dashboard.Criteria_API.metric.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetPosition;
import com.axlero.dashboard.Criteria_API.widget.dto.WidgetResponse;
import com.axlero.dashboard.Criteria_API.widget.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.widget.enums.ChartType;
import com.axlero.dashboard.Criteria_API.metric.enums.DateBucket;
import com.axlero.dashboard.Criteria_API.metric.query.FiltersJson;

import java.util.List;

/** WidgetConfig (database shape) -> WidgetResponse (contract shape). Call inside a transaction (the dataset is lazy). */
public final class WidgetMapper {

    public WidgetMapper() {
    }

    public static WidgetResponse toResponse(WidgetConfig widget) {
        List<FilterDto> filters = FiltersJson.read(widget.getFiltersJson());
        MetricQueryDto query = new MetricQueryDto(
                widget.getDataset().getDatasetKey(),
                widget.getMetricColumnKey(),
                Aggregation.valueOf(widget.getAggregation()),
                widget.getGroupByColumnKey(),
                widget.getDateBucket() == null ? null : DateBucket.valueOf(widget.getDateBucket()),
                filters);
        boolean hasPosition = widget.getPositionX() != null || widget.getPositionY() != null
                || widget.getPositionW() != null || widget.getPositionH() != null;
        WidgetPosition position = hasPosition
                ? new WidgetPosition(widget.getPositionX(), widget.getPositionY(), widget.getPositionW(), widget.getPositionH())
                : null;
        return new WidgetResponse(widget.getId(), widget.getDashboard().getId(), widget.getWidgetName(),
                ChartType.valueOf(widget.getChartType()), position, query);
    }
}
