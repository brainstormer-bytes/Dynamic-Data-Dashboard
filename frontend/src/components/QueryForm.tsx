import React from 'react';
import { Plus, Trash2 } from 'lucide-react';
import type {
  Aggregation,
  ChartType,
  DatasetResponse,
  DateBucket,
  Filter,
  FilterOperator,
  MetricQuery,
} from '../api/types';
import { ALLOWED_OPERATORS, getColumn } from '../utils/queryValidator';

export interface FilterDraft {
  field: string;
  operator: FilterOperator;
  rawValue: string;
}

export interface QueryDraftState {
  datasetKey: string;
  metricField: string;
  aggregation: Aggregation;
  groupByField: string;
  dateBucket: DateBucket;
  filters: FilterDraft[];
}

export function createInitialQueryDraft(
  datasets: DatasetResponse[],
  initialQuery?: MetricQuery,
): QueryDraftState {
  const defaultDataset = datasets.find((d) => d.key === initialQuery?.datasetKey) ?? datasets[0];
  return {
    datasetKey: initialQuery?.datasetKey ?? defaultDataset?.key ?? '',
    metricField: initialQuery?.metricField ?? defaultDataset?.columns[0]?.key ?? '',
    aggregation: initialQuery?.aggregation ?? defaultDataset?.columns[0]?.allowedAggregations[0] ?? 'COUNT',
    groupByField: initialQuery?.groupByField ?? '',
    dateBucket: initialQuery?.dateBucket ?? 'DAY',
    filters: (initialQuery?.filters ?? []).map((f) => ({
      field: f.field,
      operator: f.operator,
      rawValue: Array.isArray(f.value) ? f.value.join(', ') : String(f.value),
    })),
  };
}

/** Converts YYYY-MM-DD (from <input type="date">) to YYYY-MM-DDT00:00:00 expected by openapi_v2_6. */
function normalizeDateValue(raw: string): string {
  const trimmed = raw.trim();
  if (/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
    return `${trimmed}T00:00:00`;
  }
  return trimmed;
}

/** Strips T00:00:00 so <input type="date"> renders cleanly. */
function toDateInputValue(raw: string): string {
  const trimmed = raw.trim();
  const match = /^(\d{4}-\d{2}-\d{2})/.exec(trimmed);
  return match ? match[1] : trimmed;
}

export function buildMetricQuery(
  draft: QueryDraftState,
  dataset: DatasetResponse | undefined,
  chartType?: ChartType,
): MetricQuery {
  const groupCol = getColumn(dataset, draft.groupByField);
  const builtFilters: Filter[] = draft.filters.map((f) => {
    const col = getColumn(dataset, f.field);
    const parseScalar = (raw: string): string | number => {
      const trimmed = raw.trim();
      if (col?.dataType === 'NUMBER') {
        const n = Number(trimmed);
        return Number.isFinite(n) ? n : trimmed;
      }
      if (col?.dataType === 'DATE') {
        return normalizeDateValue(trimmed);
      }
      return trimmed;
    };
    return {
      field: f.field,
      operator: f.operator,
      value:
        f.operator === 'IN'
          ? f.rawValue
              .split(',')
              .map((s) => s.trim())
              .filter(Boolean)
              .map(parseScalar)
          : parseScalar(f.rawValue),
    };
  });

  const query: MetricQuery = {
    datasetKey: draft.datasetKey,
    metricField: draft.metricField,
    aggregation: draft.aggregation,
    groupByField: chartType === 'KPI' || !draft.groupByField ? null : draft.groupByField,
    filters: builtFilters,
  };
  if (query.groupByField && groupCol?.dataType === 'DATE') {
    query.dateBucket = draft.dateBucket;
  }
  return query;
}

interface QueryFormProps {
  datasets: DatasetResponse[];
  draft: QueryDraftState;
  chartType?: ChartType;
  fieldErrors: Record<string, string>;
  onChange: (next: QueryDraftState) => void;
  idPrefix?: string;
}

export const QueryForm: React.FC<QueryFormProps> = ({
  datasets,
  draft,
  chartType,
  fieldErrors,
  onChange,
  idPrefix = 'qf',
}) => {
  const dataset = datasets.find((d) => d.key === draft.datasetKey);
  const metricCol = getColumn(dataset, draft.metricField);
  const groupCol = getColumn(dataset, draft.groupByField);
  const groupableCols = dataset?.columns.filter((c) => c.groupable) ?? [];
  const filterableCols = dataset?.columns.filter((c) => c.filterable) ?? [];

  const handleDatasetChange = (nextKey: string) => {
    const nextDs = datasets.find((d) => d.key === nextKey);
    const firstCol = nextDs?.columns[0];
    onChange({
      datasetKey: nextKey,
      metricField: firstCol?.key ?? '',
      aggregation: firstCol?.allowedAggregations[0] ?? 'COUNT',
      groupByField: '',
      dateBucket: 'DAY',
      filters: [],
    });
  };

  const handleMetricChange = (nextMetric: string) => {
    const col = getColumn(dataset, nextMetric);
    const nextAgg =
      col && !col.allowedAggregations.includes(draft.aggregation)
        ? (col.allowedAggregations[0] ?? 'COUNT')
        : draft.aggregation;
    onChange({ ...draft, metricField: nextMetric, aggregation: nextAgg });
  };

  const addFilter = () => {
    const col = filterableCols[0];
    if (!col) return;
    onChange({
      ...draft,
      filters: [...draft.filters, { field: col.key, operator: ALLOWED_OPERATORS[col.dataType][0], rawValue: '' }],
    });
  };

  return (
    <div className="stack">
      <div className="form-grid">
        <div className="field">
          <label htmlFor={`${idPrefix}-dataset`}>Dataset</label>
          <select
            id={`${idPrefix}-dataset`}
            className="select"
            value={draft.datasetKey}
            onChange={(e) => handleDatasetChange(e.target.value)}
          >
            {datasets.map((ds) => (
              <option key={ds.key} value={ds.key}>
                {ds.label} ({ds.key})
              </option>
            ))}
          </select>
          {fieldErrors['query.datasetKey'] && <span className="field-error">{fieldErrors['query.datasetKey']}</span>}
        </div>

        <div className="field">
          <label htmlFor={`${idPrefix}-metric`}>Metric column</label>
          <select
            id={`${idPrefix}-metric`}
            className="select"
            value={draft.metricField}
            onChange={(e) => handleMetricChange(e.target.value)}
          >
            {(dataset?.columns ?? []).map((c) => (
              <option key={c.key} value={c.key}>
                {c.label} ({c.dataType})
              </option>
            ))}
          </select>
          {fieldErrors['query.metricField'] && <span className="field-error">{fieldErrors['query.metricField']}</span>}
        </div>

        <div className="field">
          <label htmlFor={`${idPrefix}-agg`}>Aggregation</label>
          <select
            id={`${idPrefix}-agg`}
            className="select"
            value={draft.aggregation}
            onChange={(e) => onChange({ ...draft, aggregation: e.target.value as Aggregation })}
          >
            {(metricCol?.allowedAggregations ?? ['COUNT']).map((agg) => (
              <option key={agg} value={agg}>
                {agg}
              </option>
            ))}
          </select>
          {fieldErrors['query.aggregation'] && <span className="field-error">{fieldErrors['query.aggregation']}</span>}
        </div>

        {chartType !== 'KPI' && (
          <div className="field">
            <label htmlFor={`${idPrefix}-group`}>Group by</label>
            <select
              id={`${idPrefix}-group`}
              className="select"
              value={draft.groupByField}
              onChange={(e) => onChange({ ...draft, groupByField: e.target.value })}
            >
              <option value="">None (single total)</option>
              {groupableCols.map((c) => (
                <option key={c.key} value={c.key}>
                  {c.label} ({c.dataType})
                </option>
              ))}
            </select>
            {fieldErrors['query.groupByField'] && (
              <span className="field-error">{fieldErrors['query.groupByField']}</span>
            )}
          </div>
        )}

        {chartType !== 'KPI' && groupCol?.dataType === 'DATE' && (
          <div className="field">
            <label htmlFor={`${idPrefix}-bucket`}>Date bucket</label>
            <select
              id={`${idPrefix}-bucket`}
              className="select"
              value={draft.dateBucket}
              onChange={(e) => onChange({ ...draft, dateBucket: e.target.value as DateBucket })}
            >
              <option value="DAY">Day (YYYY-MM-DD)</option>
              <option value="MONTH">Month (YYYY-MM)</option>
            </select>
            {fieldErrors['query.dateBucket'] && <span className="field-error">{fieldErrors['query.dateBucket']}</span>}
          </div>
        )}
      </div>

      <div className="stack" style={{ gap: '0.5rem' }}>
        <div className="row-between">
          <strong style={{ fontSize: '0.88rem' }}>Filters (AND)</strong>
          <button
            type="button"
            className="btn btn-sm"
            onClick={addFilter}
            disabled={filterableCols.length === 0 || draft.filters.length >= 20}
          >
            <Plus size={14} /> Add filter
          </button>
        </div>
        {fieldErrors['query.filters'] && <span className="field-error">{fieldErrors['query.filters']}</span>}
        {draft.filters.map((f, idx) => {
          const col = getColumn(dataset, f.field);
          const ops = col ? ALLOWED_OPERATORS[col.dataType] : ['EQ'];
          const useDatePicker = col?.dataType === 'DATE' && f.operator !== 'IN';
          return (
            <div key={idx} className="row" style={{ alignItems: 'flex-start' }}>
              <select
                className="select"
                style={{ maxWidth: 180 }}
                value={f.field}
                onChange={(e) => {
                  const nextField = e.target.value;
                  const nextCol = getColumn(dataset, nextField);
                  const nextOp = nextCol ? ALLOWED_OPERATORS[nextCol.dataType][0] : 'EQ';
                  onChange({
                    ...draft,
                    filters: draft.filters.map((item, i) =>
                      i === idx ? { field: nextField, operator: nextOp, rawValue: '' } : item,
                    ),
                  });
                }}
              >
                {filterableCols.map((c) => (
                  <option key={c.key} value={c.key}>
                    {c.label}
                  </option>
                ))}
              </select>
              <select
                className="select"
                style={{ maxWidth: 120 }}
                value={f.operator}
                onChange={(e) =>
                  onChange({
                    ...draft,
                    filters: draft.filters.map((item, i) =>
                      i === idx ? { ...item, operator: e.target.value as FilterOperator } : item,
                    ),
                  })
                }
              >
                {ops.map((op) => (
                  <option key={op} value={op}>
                    {op}
                  </option>
                ))}
              </select>
              <div style={{ flex: 1 }}>
                {useDatePicker ? (
                  <input
                    type="date"
                    className="input"
                    value={toDateInputValue(f.rawValue)}
                    onChange={(e) =>
                      onChange({
                        ...draft,
                        filters: draft.filters.map((item, i) =>
                          i === idx ? { ...item, rawValue: e.target.value } : item,
                        ),
                      })
                    }
                  />
                ) : (
                  <input
                    className="input"
                    value={f.rawValue}
                    placeholder={
                      f.operator === 'IN'
                        ? col?.dataType === 'DATE'
                          ? '2026-10-01, 2026-10-02'
                          : 'Comma-separated values'
                        : 'Value'
                    }
                    onChange={(e) =>
                      onChange({
                        ...draft,
                        filters: draft.filters.map((item, i) =>
                          i === idx ? { ...item, rawValue: e.target.value } : item,
                        ),
                      })
                    }
                  />
                )}
                {fieldErrors[`query.filters[${idx}].field`] && (
                  <span className="field-error">{fieldErrors[`query.filters[${idx}].field`]}</span>
                )}
                {fieldErrors[`query.filters[${idx}].operator`] && (
                  <span className="field-error">{fieldErrors[`query.filters[${idx}].operator`]}</span>
                )}
                {fieldErrors[`query.filters[${idx}].value`] && (
                  <span className="field-error">{fieldErrors[`query.filters[${idx}].value`]}</span>
                )}
              </div>
              <button
                type="button"
                className="btn btn-danger-outline btn-sm"
                onClick={() => onChange({ ...draft, filters: draft.filters.filter((_, i) => i !== idx) })}
                aria-label="Remove filter"
              >
                <Trash2 size={14} />
              </button>
            </div>
          );
        })}
      </div>
    </div>
  );
};
