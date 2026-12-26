import React, { useMemo, useState } from 'react';
import { Plus, Trash2, Play, X } from 'lucide-react';
import { metricsApi } from '../api/endpoints';
import { normalizeApiError } from '../api/errors';
import type {
  Aggregation,
  ChartType,
  DatasetResponse,
  DateBucket,
  Filter,
  FilterOperator,
  MetricQuery,
  MetricResult,
  WidgetRequest,
  WidgetResponse,
} from '../api/types';
import { ALLOWED_OPERATORS, getColumn, validateMetricQuery } from '../utils/queryValidator';
import { ChartRenderer } from './ChartRenderer';
import { Play, X } from 'lucide-react';
import { metricsApi } from '../api/endpoints';
import { normalizeApiError } from '../api/errors';
import type { ChartType, DatasetResponse, MetricResult, WidgetRequest, WidgetResponse } from '../api/types';
import { validateMetricQuery } from '../utils/queryValidator';
import { ChartRenderer } from './ChartRenderer';
import { buildMetricQuery, createInitialQueryDraft, QueryForm, type QueryDraftState } from './QueryForm';

interface WidgetBuilderModalProps {
  workspaceId: number;
  datasets: DatasetResponse[];
  initialWidget?: WidgetResponse;
  onClose: () => void;
  onSave: (payload: WidgetRequest) => Promise<void>;
}

interface FilterDraft {
  field: string;
  operator: FilterOperator;
  rawValue: string;
}

export const WidgetBuilderModal: React.FC<WidgetBuilderModalProps> = ({
  workspaceId,
  datasets,
  initialWidget,
  onClose,
  onSave,
}) => {
  const defaultDataset = datasets.find((d) => d.key === initialWidget?.query.datasetKey) ?? datasets[0];
  const [title, setTitle] = useState(initialWidget?.title ?? '');
  const [chartType, setChartType] = useState<ChartType>(initialWidget?.chartType ?? 'BAR');
  const [datasetKey, setDatasetKey] = useState(initialWidget?.query.datasetKey ?? defaultDataset?.key ?? '');
  const [metricField, setMetricField] = useState(
    initialWidget?.query.metricField ?? defaultDataset?.columns[0]?.key ?? '',
  );
  const [aggregation, setAggregation] = useState<Aggregation>(
    initialWidget?.query.aggregation ?? defaultDataset?.columns[0]?.allowedAggregations[0] ?? 'COUNT',
  );
  const [groupByField, setGroupByField] = useState<string>(initialWidget?.query.groupByField ?? '');
  const [dateBucket, setDateBucket] = useState<DateBucket>(initialWidget?.query.dateBucket ?? 'DAY');
  const [filters, setFilters] = useState<FilterDraft[]>(() =>
    (initialWidget?.query.filters ?? []).map((f) => ({
      field: f.field,
      operator: f.operator,
      rawValue: Array.isArray(f.value) ? f.value.join(', ') : String(f.value),
    })),
  const [title, setTitle] = useState(initialWidget?.title ?? '');
  const [chartType, setChartType] = useState<ChartType>(initialWidget?.chartType ?? 'BAR');
  const [draft, setDraft] = useState<QueryDraftState>(() =>
    createInitialQueryDraft(datasets, initialWidget?.query),
  );
  const [widthSpan, setWidthSpan] = useState<number>(
    initialWidget?.position?.w ?? (initialWidget?.chartType === 'KPI' ? 4 : 6),
  );

  const [preview, setPreview] = useState<MetricResult | null>(null);
  const [previewing, setPreviewing] = useState(false);
  const [saving, setSaving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const dataset = useMemo(() => datasets.find((d) => d.key === datasetKey), [datasets, datasetKey]);
  const metricCol = getColumn(dataset, metricField);
  const groupCol = getColumn(dataset, groupByField);
  const groupableCols = dataset?.columns.filter((c) => c.groupable) ?? [];
  const filterableCols = dataset?.columns.filter((c) => c.filterable) ?? [];

  const handleDatasetChange = (nextKey: string) => {
    setDatasetKey(nextKey);
    const nextDs = datasets.find((d) => d.key === nextKey);
    const firstCol = nextDs?.columns[0];
    setMetricField(firstCol?.key ?? '');
    setAggregation(firstCol?.allowedAggregations[0] ?? 'COUNT');
    setGroupByField('');
    setFilters([]);
    setPreview(null);
  };

  const handleMetricChange = (nextMetric: string) => {
    setMetricField(nextMetric);
    const col = getColumn(dataset, nextMetric);
    if (col && !col.allowedAggregations.includes(aggregation)) {
      setAggregation(col.allowedAggregations[0] ?? 'COUNT');
    }
  };

  const buildQuery = (): MetricQuery => {
    const builtFilters: Filter[] = filters.map((f) => {
      const col = getColumn(dataset, f.field);
      const parseScalar = (raw: string): string | number => {
        const trimmed = raw.trim();
        if (col?.dataType === 'NUMBER') {
          const n = Number(trimmed);
          return Number.isFinite(n) ? n : trimmed;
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
      datasetKey,
      metricField,
      aggregation,
      groupByField: chartType === 'KPI' || !groupByField ? null : groupByField,
      filters: builtFilters,
    };
    if (query.groupByField && groupCol?.dataType === 'DATE') {
      query.dateBucket = dateBucket;
    }
    return query;
  };

  const handlePreview = async () => {
    setErrorMsg(null);
    const query = buildQuery();
  const dataset = useMemo(() => datasets.find((d) => d.key === draft.datasetKey), [datasets, draft.datasetKey]);

  const handlePreview = async () => {
    setErrorMsg(null);
    const query = buildMetricQuery(draft, dataset, chartType);
    const clientErrors = validateMetricQuery(query, dataset);
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) return;

    setPreviewing(true);
    try {
      const res = await metricsApi.query(workspaceId, query);
      setPreview(res);
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setErrorMsg(apiErr.message);
      setErrorMsg(
        apiErr.status === 429 && apiErr.retryAfterSeconds
          ? `Rate limit reached (60 queries/min). Please wait ${apiErr.retryAfterSeconds}s and retry.`
          : apiErr.message,
      );
      setFieldErrors(apiErr.fieldErrorMap());
    } finally {
      setPreviewing(false);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    const trimmedTitle = title.trim();
    const query = buildQuery();
    const query = buildMetricQuery(draft, dataset, chartType);
    const clientErrors = validateMetricQuery(query, dataset);
    if (!trimmedTitle) clientErrors.title = 'Widget title is required.';
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) return;

    setSaving(true);
    try {
      await onSave({
        title: trimmedTitle,
        chartType,
        position: initialWidget?.position ?? { x: 0, y: 0, w: chartType === 'KPI' ? 4 : 6, h: 4 },
        position: { ...(initialWidget?.position ?? { x: 0, y: 0, h: 4 }), w: widthSpan },
        query,
      });
      onClose();
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setErrorMsg(apiErr.message);
      setFieldErrors(apiErr.fieldErrorMap());
    } finally {
      setSaving(false);
    }
  };

  const addFilter = () => {
    const col = filterableCols[0];
    if (!col) return;
    setFilters((prev) => [...prev, { field: col.key, operator: ALLOWED_OPERATORS[col.dataType][0], rawValue: '' }]);
  };

  return (
    <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Widget Builder">
      <div className="modal" style={{ maxWidth: 820, maxHeight: '92vh', overflowY: 'auto' }}>
        <div className="row-between">
          <div>
            <h2 style={{ margin: 0, fontSize: '1.2rem' }}>{initialWidget ? 'Edit Widget' : 'Add Widget'}</h2>
            <p className="muted small" style={{ margin: '0.2rem 0 0' }}>
              Configure dataset, metric, grouping, and filters using validated metadata.
            </p>
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={onClose} aria-label="Close">
            <X size={18} />
          </button>
        </div>

        {errorMsg && <div className="alert alert-error">{errorMsg}</div>}

        <form onSubmit={handleSubmit} className="stack">
          <div className="form-grid">
            <div className="field">
              <label htmlFor="wb-title">Widget title</label>
              <input
                id="wb-title"
                className="input"
                maxLength={100}
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="e.g. Revenue by Region"
              />
              {fieldErrors.title && <span className="field-error">{fieldErrors.title}</span>}
            </div>

            <div className="field">
              <label htmlFor="wb-chart">Chart type</label>
              <select
                id="wb-chart"
                className="select"
                value={chartType}
                onChange={(e) => setChartType(e.target.value as ChartType)}
                onChange={(e) => {
                  const next = e.target.value as ChartType;
                  setChartType(next);
                  if (!initialWidget) setWidthSpan(next === 'KPI' ? 4 : 6);
                }}
              >
                <option value="BAR">Bar chart (BAR)</option>
                <option value="LINE">Line chart (LINE)</option>
                <option value="KPI">KPI card (KPI)</option>
              </select>
            </div>

            <div className="field">
              <label htmlFor="wb-dataset">Dataset</label>
              <select
                id="wb-dataset"
                className="select"
                value={datasetKey}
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
              <label htmlFor="wb-metric">Metric column</label>
              <select
                id="wb-metric"
                className="select"
                value={metricField}
                onChange={(e) => handleMetricChange(e.target.value)}
              >
                {(dataset?.columns ?? []).map((c) => (
                  <option key={c.key} value={c.key}>
                    {c.label} ({c.dataType})
                  </option>
                ))}
              </select>
              {fieldErrors['query.metricField'] && (
                <span className="field-error">{fieldErrors['query.metricField']}</span>
              )}
            </div>

            <div className="field">
              <label htmlFor="wb-agg">Aggregation</label>
              <select
                id="wb-agg"
                className="select"
                value={aggregation}
                onChange={(e) => setAggregation(e.target.value as Aggregation)}
              >
                {(metricCol?.allowedAggregations ?? ['COUNT']).map((agg) => (
                  <option key={agg} value={agg}>
                    {agg}
                  </option>
                ))}
              </select>
              {fieldErrors['query.aggregation'] && (
                <span className="field-error">{fieldErrors['query.aggregation']}</span>
              )}
            </div>

            {chartType !== 'KPI' && (
              <div className="field">
                <label htmlFor="wb-group">Group by</label>
                <select
                  id="wb-group"
                  className="select"
                  value={groupByField}
                  onChange={(e) => setGroupByField(e.target.value)}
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
                <label htmlFor="wb-bucket">Date bucket</label>
                <select
                  id="wb-bucket"
                  className="select"
                  value={dateBucket}
                  onChange={(e) => setDateBucket(e.target.value as DateBucket)}
                >
                  <option value="DAY">Day (YYYY-MM-DD)</option>
                  <option value="MONTH">Month (YYYY-MM)</option>
                </select>
                {fieldErrors['query.dateBucket'] && (
                  <span className="field-error">{fieldErrors['query.dateBucket']}</span>
                )}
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
                disabled={filterableCols.length === 0 || filters.length >= 20}
              >
                <Plus size={14} /> Add filter
              </button>
            </div>
            {filters.map((f, idx) => {
              const col = getColumn(dataset, f.field);
              const ops = col ? ALLOWED_OPERATORS[col.dataType] : ['EQ'];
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
                      setFilters((prev) =>
                        prev.map((item, i) => (i === idx ? { ...item, field: nextField, operator: nextOp } : item)),
                      );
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
                      setFilters((prev) =>
                        prev.map((item, i) =>
                          i === idx ? { ...item, operator: e.target.value as FilterOperator } : item,
                        ),
                      )
                    }
                  >
                    {ops.map((op) => (
                      <option key={op} value={op}>
                        {op}
                      </option>
                    ))}
                  </select>
                  <div style={{ flex: 1 }}>
                    <input
                      className="input"
                      value={f.rawValue}
                      placeholder={
                        f.operator === 'IN'
                          ? 'Comma-separated values'
                          : col?.dataType === 'DATE'
                            ? '2026-10-01T00:00:00'
                            : 'Value'
                      }
                      onChange={(e) =>
                        setFilters((prev) =>
                          prev.map((item, i) => (i === idx ? { ...item, rawValue: e.target.value } : item)),
                        )
                      }
                    />
                    {fieldErrors[`query.filters[${idx}].value`] && (
                      <span className="field-error">{fieldErrors[`query.filters[${idx}].value`]}</span>
                    )}
                    {fieldErrors[`query.filters[${idx}].operator`] && (
                      <span className="field-error">{fieldErrors[`query.filters[${idx}].operator`]}</span>
                    )}
                  </div>
                  <button
                    type="button"
                    className="btn btn-danger-outline btn-sm"
                    onClick={() => setFilters((prev) => prev.filter((_, i) => i !== idx))}
                    aria-label="Remove filter"
                  >
                    <Trash2 size={14} />
                  </button>
                </div>
              );
            })}
          </div>
              <label htmlFor="wb-width">Widget width (grid columns)</label>
              <select
                id="wb-width"
                className="select"
                value={widthSpan}
                onChange={(e) => setWidthSpan(Number(e.target.value))}
              >
                <option value={4}>Narrow (4 / 12)</option>
                <option value={6}>Half (6 / 12)</option>
                <option value={8}>Wide (8 / 12)</option>
                <option value={12}>Full width (12 / 12)</option>
              </select>
            </div>
          </div>

          <QueryForm
            datasets={datasets}
            draft={draft}
            chartType={chartType}
            fieldErrors={fieldErrors}
            onChange={(next) => {
              setDraft(next);
              setPreview(null);
            }}
            idPrefix="wb"
          />

          {preview && (
            <div className="card" style={{ background: 'var(--surface-subtle)' }}>
              <div className="row-between" style={{ marginBottom: '0.5rem' }}>
                <strong style={{ fontSize: '0.88rem' }}>Live preview</strong>
                <span className={`badge ${preview.cached ? 'badge-success' : 'badge-primary'}`}>
                  {preview.cached ? 'Cached' : 'Fresh query'}
                </span>
              </div>
              <ChartRenderer chartType={chartType} result={preview} height={220} />
            </div>
          )}

          <div className="row-between" style={{ paddingTop: '0.5rem', borderTop: '1px solid var(--border)' }}>
            <button type="button" className="btn" onClick={handlePreview} disabled={previewing || !dataset}>
              <Play size={15} />
              {previewing ? 'Running…' : 'Preview query'}
            </button>
            <div className="row">
              <button type="button" className="btn" onClick={onClose}>
                Cancel
              </button>
              <button type="submit" className="btn btn-primary" disabled={saving || !dataset}>
                {saving ? 'Saving…' : initialWidget ? 'Save changes' : 'Create widget'}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
};
