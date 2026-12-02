package com.axlero.dashboard.Criteria_API.service;

import com.axlero.dashboard.Criteria_API.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.dto.WidgetPosition;
import com.axlero.dashboard.Criteria_API.dto.WidgetResponse;
import com.axlero.dashboard.Criteria_API.entity.WidgetConfig;
import com.axlero.dashboard.Criteria_API.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.enums.ChartType;
import com.axlero.dashboard.Criteria_API.enums.DateBucket;
import com.axlero.dashboard.Criteria_API.validation.FiltersJson;

import java.util.List;

/** WidgetConfig (database shape) -> WidgetResponse (contract shape). Call inside a transaction (the dataset is lazy). */
final class WidgetMapper {

    private WidgetMapper() {
    }

    static WidgetResponse toResponse(WidgetConfig widget) {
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
