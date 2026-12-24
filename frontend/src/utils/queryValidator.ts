import type { ColumnMetadata, DataType, DatasetResponse, FilterOperator, MetricQuery } from '../api/types';

export const ALLOWED_OPERATORS: Record<DataType, FilterOperator[]> = {
  STRING: ['EQ', 'NEQ', 'IN'],
  NUMBER: ['EQ', 'NEQ', 'GT', 'GTE', 'LT', 'LTE', 'IN'],
  DATE: ['EQ', 'NEQ', 'GT', 'GTE', 'LT', 'LTE', 'IN'],
};

export const MAX_FILTERS = 20;
export const MAX_IN_VALUES = 500;

export const PASSWORD_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).{8,}$/;

export function getColumn(dataset: DatasetResponse | undefined, key: string | null | undefined): ColumnMetadata | undefined {
  if (!dataset || !key) return undefined;
  return dataset.columns.find((c) => c.key === key);
}

/**
 * Mirrors backend WidgetQueryValidator / openapi_v2_6 Query rules on the client.
 */
export function validateMetricQuery(query: MetricQuery, dataset: DatasetResponse | undefined): Record<string, string> {
  const errors: Record<string, string> = {};

  if (!dataset) {
    errors['query.datasetKey'] = 'Select a valid dataset.';
    return errors;
  }

  const metricCol = getColumn(dataset, query.metricField);
  if (!metricCol) {
    errors['query.metricField'] = `Column "${query.metricField}" does not exist in dataset "${dataset.key}".`;
  } else if (!metricCol.allowedAggregations.includes(query.aggregation)) {
    errors['query.aggregation'] = `Aggregation "${query.aggregation}" is not allowed on "${metricCol.label}".`;
  }

  if (query.groupByField) {
    const groupCol = getColumn(dataset, query.groupByField);
    if (!groupCol) {
      errors['query.groupByField'] = `Column "${query.groupByField}" does not exist in dataset "${dataset.key}".`;
    } else if (!groupCol.groupable) {
      errors['query.groupByField'] = `Column "${groupCol.label}" cannot be grouped.`;
    } else if (query.dateBucket && groupCol.dataType !== 'DATE') {
      errors['query.dateBucket'] = 'dateBucket is only allowed when grouping by a DATE column.';
    }
  } else if (query.dateBucket) {
    errors['query.dateBucket'] = 'dateBucket requires a DATE groupByField.';
  }

  const filters = query.filters ?? [];
  if (filters.length > MAX_FILTERS) {
    errors['query.filters'] = `At most ${MAX_FILTERS} filters are allowed.`;
  }

  filters.forEach((f, idx) => {
    const col = getColumn(dataset, f.field);
    if (!col) {
      errors[`query.filters[${idx}].field`] = `Unknown column "${f.field}".`;
      return;
    }
    if (!col.filterable) {
      errors[`query.filters[${idx}].field`] = `Column "${col.label}" is not filterable.`;
      return;
    }
    if (!ALLOWED_OPERATORS[col.dataType].includes(f.operator)) {
      errors[`query.filters[${idx}].operator`] = `Operator ${f.operator} is not allowed for ${col.dataType}.`;
    }
    if (f.operator === 'IN') {
      if (!Array.isArray(f.value) || f.value.length === 0) {
        errors[`query.filters[${idx}].value`] = 'IN filter requires at least one value.';
      } else if (f.value.length > MAX_IN_VALUES) {
        errors[`query.filters[${idx}].value`] = `At most ${MAX_IN_VALUES} values allowed for IN.`;
      }
    } else if (f.value === '' || f.value === null || f.value === undefined) {
      errors[`query.filters[${idx}].value`] = 'Filter value is required.';
    }
  });

  return errors;
}
