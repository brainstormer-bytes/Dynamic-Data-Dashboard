import React, { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowRight, Database, Plus, Trash2 } from 'lucide-react';
import { dashboardsApi, datasetsApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useToast } from '../context/ToastContext';
import { ArrowRight, Database, Plus, Trash2, Upload } from 'lucide-react';
import { dashboardsApi, datasetsApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useToast } from '../context/ToastContext';
import type { DatasetResponse } from '../api/types';
import { CreateDatasetModal } from '../components/CreateDatasetModal';
import { UploadCsvModal } from '../components/UploadCsvModal';

export const WorkspaceDetailPage: React.FC = () => {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const wsId = Number(workspaceId);
  const qc = useQueryClient();
  const { notify } = useToast();

  const [showCreate, setShowCreate] = useState(false);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [showCreateDataset, setShowCreateDataset] = useState(false);
  const [uploadTarget, setUploadTarget] = useState<DatasetResponse | null>(null);

  const { data: workspacesPage } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });

  const currentWorkspace = workspacesPage?.content.find((w) => w.id === wsId);
  const myRole = currentWorkspace?.role ?? 'VIEWER';
  const canEdit = myRole === 'ADMIN' || myRole === 'EDITOR';
  const isAdmin = myRole === 'ADMIN';

  const {
    data: dashboardsPage,
    isLoading: loadingDashboards,
    error: dashError,
  } = useQuery({
    queryKey: ['dashboards', wsId],
    queryFn: () => dashboardsApi.list(wsId, { size: 50 }),
    enabled: Number.isFinite(wsId),
  });

  const { data: datasets } = useQuery({
    queryKey: ['datasets', wsId],
    queryFn: () => datasetsApi.list(wsId),
    enabled: Number.isFinite(wsId),
  });

  const createDash = useMutation({
    mutationFn: () => dashboardsApi.create(wsId, { name: name.trim(), description: description.trim() || null }),
    onSuccess: () => {
      setName('');
      setDescription('');
      setShowCreate(false);
      qc.invalidateQueries({ queryKey: ['dashboards', wsId] });
      notify('Dashboard created.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const deleteDash = useMutation({
    mutationFn: (id: string) => dashboardsApi.delete(wsId, id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dashboards', wsId] });
      qc.invalidateQueries({ queryKey: ['trash', wsId] });
      notify('Dashboard moved to trash (restorable for 10 hours).', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  return (
    <div className="stack" style={{ gap: '1.5rem' }}>
      <div className="page-header">
        <div>
          <div className="row">
            <h1 className="page-title">{currentWorkspace?.name ?? `Workspace #${wsId}`}</h1>
            <span className="badge badge-primary">{myRole}</span>
          </div>
          <p className="page-subtitle">Dashboards (up to 10 per workspace) and registered dataset schemas.</p>
        </div>
        {canEdit && (
          <button type="button" className="btn btn-primary" onClick={() => setShowCreate((v) => !v)}>
            <Plus size={16} /> New dashboard
          </button>
        )}
      </div>

      {showCreate && canEdit && (
        <form
          className="card stack"
          onSubmit={(e) => {
            e.preventDefault();
            if (!name.trim()) return;
            createDash.mutate();
          }}
        >
          <div className="form-grid">
            <div className="field">
              <label htmlFor="dash-name">Dashboard name</label>
              <input
                id="dash-name"
                className="input"
                required
                maxLength={100}
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Executive Sales Overview"
              />
            </div>
            <div className="field">
              <label htmlFor="dash-desc">Description (optional)</label>
              <input
                id="dash-desc"
                className="input"
                maxLength={500}
                value={description}
                onChange={(e) => setDescription(e.target.value)}
              />
            </div>
          </div>
          <div className="row" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="btn" onClick={() => setShowCreate(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={createDash.isPending}>
              {createDash.isPending ? 'Creating…' : 'Create dashboard'}
            </button>
          </div>
        </form>
      )}

      {dashError && <div className="alert alert-error">{formatErrorForUi(dashError)}</div>}

      <section className="stack">
        <h2 style={{ margin: 0, fontSize: '1.1rem' }}>Dashboards</h2>
        {loadingDashboards ? (
          <div className="card muted">Loading dashboards…</div>
        ) : !dashboardsPage?.content.length ? (
          <div className="card empty-state">
            <strong>No dashboards yet</strong>
            <span className="small">Create a dashboard to add BAR, LINE, and KPI widgets.</span>
          </div>
        ) : (
          <div className="grid-cards">
            {dashboardsPage.content.map((d) => (
              <div key={d.id} className="card stack" style={{ justifyContent: 'space-between' }}>
                <div>
                  <div className="row-between">
                    <strong style={{ fontSize: '1.02rem' }}>{d.name}</strong>
                    <span className="badge">{d.widgetCount} widgets</span>
                  </div>
                  {d.description && (
                    <p className="muted small" style={{ margin: '0.35rem 0 0' }}>
                      {d.description}
                    </p>
                  )}
                </div>
                <div className="row-between">
                  <Link to={`/workspaces/${wsId}/dashboards/${d.id}`} className="btn btn-primary btn-sm">
                    Open <ArrowRight size={14} />
                  </Link>
                  {canEdit && (
                    <button
                      type="button"
                      className="btn btn-danger-outline btn-sm"
                      onClick={() => {
                        if (window.confirm(`Delete dashboard "${d.name}"? Its widgets will be hidden with it.`)) {
                          deleteDash.mutate(d.id);
                        }
                      }}
                    >
                      <Trash2 size={14} />
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      <section className="stack">
        <h2 style={{ margin: 0, fontSize: '1.1rem', display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
          <Database size={18} /> Datasets
        </h2>
        {!datasets?.length ? (
          <div className="card muted small">No datasets registered in this workspace yet.</div>
        ) : (
          <div className="grid-cards">
            {datasets.map((ds) => (
              <div key={ds.key} className="card stack" style={{ gap: '0.5rem' }}>
                <div className="row-between">
                  <strong>{ds.label}</strong>
                  <span className="badge">{ds.key}</span>
                </div>
                <div className="row-wrap">
                  {ds.columns.map((c) => (
                    <span key={c.key} className="badge" title={`Aggs: ${c.allowedAggregations.join(', ')}`}>
                      {c.key}: {c.dataType}
                    </span>
                  ))}
                </div>
      <section id="datasets" className="stack">
        <div className="row-between">
          <h2 style={{ margin: 0, fontSize: '1.1rem', display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
            <Database size={18} /> Datasets
          </h2>
          {isAdmin && (
            <button
              type="button"
              className="btn btn-primary btn-sm"
              disabled={(datasets?.length ?? 0) >= 5}
              title={(datasets?.length ?? 0) >= 5 ? 'Limit of 5 datasets reached' : undefined}
              onClick={() => setShowCreateDataset(true)}
            >
              <Plus size={14} /> New dataset
            </button>
          )}
        </div>
        {!datasets?.length ? (
          <div className="card empty-state">
            <strong>No datasets registered in this workspace yet</strong>
            <span className="small">
              {isAdmin
                ? 'Click "New dataset" above to register a sales dataset schema and upload CSV data.'
                : 'Ask a workspace Admin to create a dataset and upload data.'}
            </span>
          </div>
        ) : (
          <div className="grid-cards">
            {datasets.map((ds) => (
              <div key={ds.key} className="card stack" style={{ gap: '0.6rem', justifyContent: 'space-between' }}>
                <div className="stack" style={{ gap: '0.5rem' }}>
                  <div className="row-between">
                    <strong>{ds.label}</strong>
                    <span className="badge">{ds.key}</span>
                  </div>
                  <div className="row-wrap">
                    {ds.columns.map((c) => (
                      <span key={c.key} className="badge" title={`Aggs: ${c.allowedAggregations.join(', ')}`}>
                        {c.key}: {c.dataType}
                      </span>
                    ))}
                  </div>
                </div>
                {isAdmin && (
                  <div className="row" style={{ justifyContent: 'flex-end' }}>
                    <button
                      type="button"
                      className="btn btn-sm"
                      onClick={() => setUploadTarget(ds)}
                    >
                      <Upload size={14} /> Upload CSV
                    </button>
                  </div>
                )}
              </div>
            ))}
          </div>
        )}
      </section>

      {showCreateDataset && (
        <CreateDatasetModal
          workspaceId={wsId}
          onClose={() => setShowCreateDataset(false)}
          onCreated={() => {
            qc.invalidateQueries({ queryKey: ['datasets', wsId] });
            notify('Dataset created.', 'success');
          }}
        />
      )}

      {uploadTarget && (
        <UploadCsvModal
          workspaceId={wsId}
          datasetKey={uploadTarget.key}
          datasetLabel={uploadTarget.label}
          onClose={() => setUploadTarget(null)}
          onImported={(rows) => {
            qc.invalidateQueries({ queryKey: ['widgetData', wsId] });
            notify(`Imported ${rows} rows into ${uploadTarget.label}. Metric cache cleared.`, 'success');
          }}
        />
      )}
    </div>
  );
};
