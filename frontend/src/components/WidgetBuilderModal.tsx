import React, { useMemo, useState } from 'react';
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

export const WidgetBuilderModal: React.FC<WidgetBuilderModalProps> = ({
  workspaceId,
  datasets,
  initialWidget,
  onClose,
  onSave,
}) => {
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
