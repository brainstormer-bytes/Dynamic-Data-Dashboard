import React, { useEffect, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Play, Save } from 'lucide-react';
import { dashboardsApi, datasetsApi, metricsApi, widgetsApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi, normalizeApiError } from '../api/errors';
import { useToast } from '../context/ToastContext';
import type { ChartType, MetricResult } from '../api/types';
import { validateMetricQuery } from '../utils/queryValidator';
import { ChartRenderer } from '../components/ChartRenderer';
import {
  buildMetricQuery,
  createInitialQueryDraft,
  QueryForm,
  type QueryDraftState,
} from '../components/QueryForm';

export const ExploreDataPage: React.FC = () => {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const wsId = Number(workspaceId);
  const qc = useQueryClient();
  const { notify } = useToast();

  const { data: workspacesPage } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });
  const myRole = workspacesPage?.content.find((w) => w.id === wsId)?.role ?? 'VIEWER';
  const canEdit = myRole === 'ADMIN' || myRole === 'EDITOR';
  const isAdmin = myRole === 'ADMIN';

  const { data: datasets = [], isLoading: loadingDatasets, error: datasetsError } = useQuery({
    queryKey: ['datasets', wsId],
    queryFn: () => datasetsApi.list(wsId),
    enabled: Number.isFinite(wsId),
  });

  const { data: dashboardsPage } = useQuery({
    queryKey: ['dashboards', wsId],
    queryFn: () => dashboardsApi.list(wsId, { size: 50 }),
    enabled: Number.isFinite(wsId) && canEdit,
  });

  const [chartType, setChartType] = useState<ChartType>('BAR');
  const [draft, setDraft] = useState<QueryDraftState>(() => createInitialQueryDraft([]));
  const [result, setResult] = useState<MetricResult | null>(null);
  const [running, setRunning] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  // Save as widget state (Editors & Admins)
  const [widgetTitle, setWidgetTitle] = useState('');
  const [targetDashboardId, setTargetDashboardId] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (datasets.length > 0 && !draft.datasetKey) {
      setDraft(createInitialQueryDraft(datasets));
    }
  }, [datasets, draft.datasetKey]);

  useEffect(() => {
    if (dashboardsPage?.content.length && !targetDashboardId) {
      setTargetDashboardId(dashboardsPage.content[0].id);
    }
  }, [dashboardsPage, targetDashboardId]);

  const dataset = useMemo(() => datasets.find((d) => d.key === draft.datasetKey), [datasets, draft.datasetKey]);

  const handleRun = async (e?: React.FormEvent) => {
    e?.preventDefault();
    setErrorMsg(null);
    const query = buildMetricQuery(draft, dataset, chartType);
    const clientErrors = validateMetricQuery(query, dataset);
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) return;

    setRunning(true);
    try {
      const res = await metricsApi.query(wsId, query);
      setResult(res);
    } catch (err) {
      const apiErr = normalizeApiError(err);
      setErrorMsg(
        apiErr.status === 429 && apiErr.retryAfterSeconds
          ? `Rate limit reached (60 queries/min). Please wait ${apiErr.retryAfterSeconds} seconds and try again.`
          : apiErr.status === 429
            ? 'Rate limit reached (60 queries/min). Please wait a moment and try again.'
            : apiErr.message,
      );
      setFieldErrors(apiErr.fieldErrorMap());
    } finally {
      setRunning(false);
    }
  };

  const handleSaveAsWidget = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!canEdit || !targetDashboardId || !widgetTitle.trim() || !dataset) return;
    const query = buildMetricQuery(draft, dataset, chartType);
    const clientErrors = validateMetricQuery(query, dataset);
    setFieldErrors(clientErrors);
    if (Object.keys(clientErrors).length > 0) return;

    setSaving(true);
    try {
      await widgetsApi.create(wsId, targetDashboardId, {
        title: widgetTitle.trim(),
        chartType,
        position: { x: 0, y: 0, w: chartType === 'KPI' ? 4 : 6, h: 4 },
        query,
      });
      qc.invalidateQueries({ queryKey: ['dashboard', wsId, targetDashboardId] });
      qc.invalidateQueries({ queryKey: ['dashboards', wsId] });
      setWidgetTitle('');
      notify('Widget saved to dashboard.', 'success');
    } catch (err) {
      notify(formatErrorForUi(err), 'error');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Explore data</h1>
          <p className="page-subtitle">
            Run ad-hoc Criteria API metric queries (60 queries/min limit). Results render as chart and table.
          </p>
        </div>
        <span className="badge badge-primary">{myRole}</span>
      </div>

      {datasetsError && <div className="alert alert-error">{formatErrorForUi(datasetsError)}</div>}

      {loadingDatasets ? (
        <div className="card muted">Loading datasets…</div>
      ) : !datasets.length ? (
        <div className="card empty-state">
          <strong>Create a dataset first.</strong>
          <span className="small">
            {isAdmin ? (
              <>
                Go to the <Link to={`/workspaces/${wsId}#datasets`}>Datasets section</Link> to create a dataset and upload CSV data.
              </>
            ) : (
              'Ask a workspace Admin to create a dataset and upload data before exploring metrics.'
            )}
          </span>
        </div>
      ) : (
        <>
          <form onSubmit={handleRun} className="card stack">
            <div className="row-between">
              <strong style={{ fontSize: '0.95rem' }}>Query builder</strong>
              <select
                className="select"
                style={{ width: 170 }}
                value={chartType}
                onChange={(e) => setChartType(e.target.value as ChartType)}
                aria-label="Chart type"
              >
                <option value="BAR">Bar chart (BAR)</option>
                <option value="LINE">Line chart (LINE)</option>
                <option value="KPI">KPI card (KPI)</option>
              </select>
            </div>

            {errorMsg && <div className="alert alert-error">{errorMsg}</div>}

            <QueryForm
              datasets={datasets}
              draft={draft}
              chartType={chartType}
              fieldErrors={fieldErrors}
              onChange={setDraft}
              idPrefix="exp"
            />

            <div className="row" style={{ justifyContent: 'flex-end', paddingTop: '0.35rem' }}>
              <button type="submit" className="btn btn-primary" disabled={running || !dataset}>
                <Play size={15} />
                {running ? 'Running…' : 'Run query'}
              </button>
            </div>
          </form>

          {result && (
            <div className="stack" style={{ gap: '1rem' }}>
              <div className="card stack">
                <div className="row-between">
                  <div>
                    <strong style={{ fontSize: '1rem' }}>
                      {result.aggregation}({result.metricField})
                      {result.groupByField ? ` by ${result.groupByField}` : ''}
                    </strong>
                    {result.generatedAt && (
                      <div className="muted small">
                        Generated {new Date(result.generatedAt).toLocaleString()}
                      </div>
                    )}
                  </div>
                  <span className={`badge ${result.cached ? 'badge-success' : 'badge-primary'}`}>
                    {result.cached ? 'Cached' : 'Fresh query'}
                  </span>
                </div>
                <ChartRenderer chartType={chartType} result={result} height={280} />
              </div>

              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>{result.groupByField ?? 'Label'}</th>
                      <th>Value</th>
                    </tr>
                  </thead>
                  <tbody>
                    {!result.points.length ? (
                      <tr>
                        <td colSpan={2} className="muted">
                          No rows matched your query.
                        </td>
                      </tr>
                    ) : (
                      result.points.map((pt, idx) => (
                        <tr key={`${pt.label}-${idx}`}>
                          <td>{pt.label}</td>
                          <td style={{ fontVariantNumeric: 'tabular-nums' }}>
                            {new Intl.NumberFormat(undefined, { maximumFractionDigits: 6 }).format(pt.value)}
                          </td>
                        </tr>
                      ))
                    )}
                  </tbody>
                </table>
              </div>

              {canEdit && (
                <form onSubmit={handleSaveAsWidget} className="card row-wrap">
                  <strong style={{ fontSize: '0.9rem' }}>Save as widget:</strong>
                  <input
                    className="input"
                    style={{ flex: 1, minWidth: 180 }}
                    maxLength={100}
                    required
                    placeholder="Widget title"
                    value={widgetTitle}
                    onChange={(e) => setWidgetTitle(e.target.value)}
                  />
                  <select
                    className="select"
                    style={{ minWidth: 200 }}
                    value={targetDashboardId}
                    onChange={(e) => setTargetDashboardId(e.target.value)}
                    disabled={!dashboardsPage?.content.length}
                  >
                    {!dashboardsPage?.content.length ? (
                      <option value="">No dashboards yet</option>
                    ) : (
                      dashboardsPage.content.map((d) => (
                        <option key={d.id} value={d.id}>
                          {d.name}
                        </option>
                      ))
                    )}
                  </select>
                  <button
                    type="submit"
                    className="btn btn-primary"
                    disabled={saving || !targetDashboardId || !widgetTitle.trim()}
                  >
                    <Save size={15} /> {saving ? 'Saving…' : 'Save widget'}
                  </button>
                </form>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
};
