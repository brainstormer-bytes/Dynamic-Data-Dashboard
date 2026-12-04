package com.axlero.dashboard.Criteria_API.metric.validation;

import com.axlero.dashboard.Criteria_API.dataset.validation.ColumnRule;
import com.axlero.dashboard.Criteria_API.exception.ErrorResponse.FieldError;
import com.axlero.dashboard.Criteria_API.metric.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.metric.dto.MetricQueryDto;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;
import com.axlero.dashboard.Criteria_API.metric.enums.FilterOperator;
import com.axlero.dashboard.Criteria_API.validation.PlainText;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Checks a widget's saved query against the dataset's column rules BEFORE the widget is stored (openapi 2.5.0).
 * Every field name is looked up in the dataset's own column map; every operator, aggregation and value type is checked
 * against fixed rules. A query that passes here can only name columns the dataset allows. Errors use the request's
 * field paths ("query.metricField", "query.filters[0].operator", ...). Nothing here builds SQL.
 */
public final class WidgetQueryValidator {

    /** Default limits; the service passes the configured ones (app.query.*). */
    public static final int DEFAULT_MAX_FILTERS = 20;
    public static final int DEFAULT_MAX_IN_VALUES = 500;
    static final int MAX_STRING_VALUE = 200;
    static final int MAX_NUMBER_TEXT = 40;

    private WidgetQueryValidator() {
    }

    public static List<FieldError> validate(MetricQueryDto query, Map<String, ColumnRule> columns,
                                            int maxFilters, int maxInValues) {
        List<FieldError> errors = new ArrayList<>();
        String datasetKey = query.datasetKey();

        ColumnRule metric = columns.get(query.metricField());
        if (metric == null) {
            errors.add(new FieldError("query.metricField", "metricField is not a column of dataset " + datasetKey));
        } else if (query.aggregation() != null && !metric.allowedAggregations().contains(query.aggregation())) {
            errors.add(new FieldError("query.aggregation",
                    query.aggregation() + " is not allowed for column " + query.metricField()));
        }

        ColumnRule groupBy = null;
        boolean hasGroupBy = query.groupByField() != null && !query.groupByField().isBlank();
        if (hasGroupBy) {
            groupBy = columns.get(query.groupByField());
            if (groupBy == null) {
                errors.add(new FieldError("query.groupByField", "groupByField is not a column of dataset " + datasetKey));
            } else if (!groupBy.groupable() || !groupBy.dataType().canBeGrouped()) {
                errors.add(new FieldError("query.groupByField", "column " + query.groupByField() + " is not groupable"));
            }
        }

        if (query.dateBucket() != null) {
            if (!hasGroupBy || groupBy == null || groupBy.dataType() != DataType.DATE) {
                errors.add(new FieldError("query.dateBucket", "dateBucket is only allowed with a DATE groupByField"));
            }
        }

        List<FilterDto> filters = query.filters() == null ? List.of() : query.filters();
        if (filters.size() > maxFilters) {
            errors.add(new FieldError("query.filters", "at most " + maxFilters + " filters are allowed"));
        } else {
            for (int i = 0; i < filters.size(); i++) {
                validateFilter(filters.get(i), "query.filters[" + i + "]", columns, maxInValues, errors);
            }
        }
        return errors;
    }

    private static void validateFilter(FilterDto filter, String at, Map<String, ColumnRule> columns,
                                       int maxInValues, List<FieldError> errors) {
        if (filter == null) {
            errors.add(new FieldError(at, "filter is required"));
            return;
        }
        ColumnRule column = columns.get(filter.field());
        if (column == null) {
            errors.add(new FieldError(at + ".field", "field is not a column of this dataset"));
            return;
        }
        if (!column.filterable()) {
            errors.add(new FieldError(at + ".field", "column " + filter.field() + " is not filterable"));
            return;
        }
        FilterOperator operator = filter.operator();
        if (operator == null || !column.dataType().allowedOperators().contains(operator)) {
            errors.add(new FieldError(at + ".operator",
                    "operator " + operator + " is not allowed for a " + column.dataType() + " column"));
            return;
        }

        Object value = filter.value();
        if (operator == FilterOperator.IN) {
            if (!(value instanceof List<?> values) || values.isEmpty()) {
                errors.add(new FieldError(at + ".value", "IN needs a non-empty array"));
            } else if (values.size() > maxInValues) {
                errors.add(new FieldError(at + ".value", "IN accepts at most " + maxInValues + " values"));
            } else {
                for (Object element : values) {
                    String problem = scalarProblem(element, column.dataType());
                    if (problem != null) {
                        errors.add(new FieldError(at + ".value", problem));
                        break;
                    }
                }
            }
        } else {
            if (value instanceof List<?>) {
                errors.add(new FieldError(at + ".value", "operator " + operator + " takes a single value, not an array"));
            } else {
                String problem = scalarProblem(value, column.dataType());
                if (problem != null) {
                    errors.add(new FieldError(at + ".value", problem));
                }
            }
        }
    }

    /** null when the value is acceptable for the type, otherwise the message. */
    static String scalarProblem(Object value, DataType type) {
        switch (type) {
            case STRING -> {
                if (!(value instanceof String text) || !PlainText.isValid(text, MAX_STRING_VALUE)) {
                    return "value must be a plain text string of 1 to " + MAX_STRING_VALUE + " characters";
                }
            }
            case NUMBER -> {
                if (value instanceof Number number) {
                    if (number instanceof Double d && (d.isNaN() || d.isInfinite())) {
                        return "value must be a finite number";
                    }
                    return null;
                }
                if (!(value instanceof String text) || text.length() > MAX_NUMBER_TEXT || !isDecimal(text)) {
                    return "value must be a number";
                }
            }
            case DATE -> {
                if (!(value instanceof String text) || !isLocalDateTime(text)) {
                    return "value must be an ISO local date-time such as 2026-10-01T00:00:00";
                }
            }
        }
        return null;
    }

    private static boolean isDecimal(String text) {
        try {
            new BigDecimal(text);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean isLocalDateTime(String text) {
        try {
            LocalDateTime.parse(text);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
