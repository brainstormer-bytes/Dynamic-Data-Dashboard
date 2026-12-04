package com.axlero.dashboard.Criteria_API.metric.enums;

import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;

/** openapi Filter.operator. Which ones a column accepts depends on its {@link DataType}. */
public enum FilterOperator {
    EQ, NEQ, GT, GTE, LT, LTE, IN
}
