package com.axlero.dashboard.Criteria_API.dataset.validation;

import com.axlero.dashboard.Criteria_API.metric.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.dataset.enums.DataType;

import java.util.Set;

/** What the dataset says about one column (a DATASET_COLUMNS row without the persistence parts). */
public record ColumnRule(DataType dataType, boolean groupable, boolean filterable, Set<Aggregation> allowedAggregations) {
}
