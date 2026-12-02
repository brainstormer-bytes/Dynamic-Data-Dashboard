package com.axlero.dashboard.Criteria_API.validation;

import com.axlero.dashboard.Criteria_API.enums.Aggregation;
import com.axlero.dashboard.Criteria_API.enums.DataType;

import java.util.Set;

/** What the dataset says about one column (a DATASET_COLUMNS row without the persistence parts). */
public record ColumnRule(DataType dataType, boolean groupable, boolean filterable, Set<Aggregation> allowedAggregations) {
}
