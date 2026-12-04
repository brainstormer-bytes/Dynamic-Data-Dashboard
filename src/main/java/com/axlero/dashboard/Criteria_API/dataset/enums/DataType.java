package com.axlero.dashboard.Criteria_API.dataset.enums;

import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.metric.enums.FilterOperator;

import java.util.EnumSet;
import java.util.Set;

/**
 * Column data type (openapi ColumnMetadata.dataType, CHECK on dataset_columns.data_type) and what each type may do.
 * One table for the whole backend: dataset creation, widget validation and later the query engine all read it here.
 */
public enum DataType {
    NUMBER(EnumSet.allOf(FilterOperator.class),
            EnumSet.of(Aggregation.SUM, Aggregation.COUNT, Aggregation.AVG, Aggregation.MIN, Aggregation.MAX), false),
    STRING(EnumSet.of(FilterOperator.EQ, FilterOperator.NEQ, FilterOperator.IN),
            EnumSet.of(Aggregation.COUNT), true),
    DATE(EnumSet.allOf(FilterOperator.class),
            EnumSet.of(Aggregation.COUNT), true);

    private final Set<FilterOperator> operators;
    private final Set<Aggregation> aggregations;
    private final boolean groupable;

    DataType(Set<FilterOperator> operators, Set<Aggregation> aggregations, boolean groupable) {
        this.operators = operators;
        this.aggregations = aggregations;
        this.groupable = groupable;
    }

    public Set<FilterOperator> allowedOperators() {
        return operators;
    }

    /** The aggregations a column of this type may offer. */
    public Set<Aggregation> allowedAggregations() {
        return aggregations;
    }

    /** NUMBER columns are never grouped (openapi: groupable columns are STRING or DATE). */
    public boolean canBeGrouped() {
        return groupable;
    }
}
