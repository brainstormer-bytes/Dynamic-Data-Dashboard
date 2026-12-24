import React, { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Download, Edit2, Plus, RefreshCw, Trash2 } from 'lucide-react';
import { dashboardsApi, datasetsApi, widgetsApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useToast } from '../context/ToastContext';
import type { ExportFormat, WidgetRequest, WidgetResponse } from '../api/types';
import { ChartRenderer } from '../components/ChartRenderer';
import { WidgetBuilderModal } from '../components/WidgetBuilderModal';

const WidgetCard: React.FC<{
  workspaceId: number;
  dashboardId: string;
  widget: WidgetResponse;
  canEdit: boolean;
  onEdit: (w: WidgetResponse) => void;
  onDelete: (id: string) => void;
}> = ({ workspaceId, dashboardId, widget, canEdit, onEdit, onDelete }) => {
  const { notify } = useToast();
  const [exporting, setExporting] = useState<ExportFormat | null>(null);

  const { data, isLoading, error, refetch, isFetching } = useQuery({
    queryKey: ['widgetData', workspaceId, dashboardId, widget.id],
    queryFn: () => widgetsApi.getData(workspaceId, dashboardId, widget.id),
  });

  const handleExport = async (format: ExportFormat) => {
    setExporting(format);
    try {
      const { blob, filename } = await widgetsApi.exportData(workspaceId, dashboardId, widget.id, format);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = filename;
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
      notify(`Downloaded ${filename}`, 'success');
    } catch (err) {
      // Blob error responses may not be parsed as JSON automatically; show clean fallback
      notify(formatErrorForUi(err), 'error');
    } finally {
      setExporting(null);
    }
  };

  const spanClass = widget.chartType === 'KPI' ? 'widget-span-4' : 'widget-span-6';

  return (
    <div className={`card stack ${spanClass}`} style={{ gap: '0.75rem' }}>
      <div className="row-between" style={{ alignItems: 'flex-start' }}>
        <div>
          <strong style={{ fontSize: '1rem' }}>{widget.title}</strong>
          <div className="row" style={{ marginTop: '0.25rem' }}>
            <span className="badge">{widget.chartType}</span>
            {data && (
              <span className={`badge ${data.cached ? 'badge-success' : 'badge-primary'}`}>
                {data.cached ? 'Cached' : 'Live'}
              </span>
            )}
          </div>
        </div>
        <div className="row" style={{ gap: '0.25rem' }}>
          <button
            type="button"
            className="btn btn-ghost btn-sm"
            onClick={() => refetch()}
            disabled={isFetching}
            title="Refresh data"
          >
            <RefreshCw size={14} />
          </button>
          {canEdit && (
            <>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => handleExport('CSV')}
                disabled={exporting !== null}
                title="Export CSV"
              >
                <Download size={14} /> CSV
              </button>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => handleExport('XLSX')}
                disabled={exporting !== null}
                title="Export XLSX"
              >
                XLSX
              </button>
              <button type="button" className="btn btn-ghost btn-sm" onClick={() => onEdit(widget)} title="Edit widget">
                <Edit2 size={14} />
              </button>
              <button
                type="button"
                className="btn btn-ghost btn-sm"
                onClick={() => onDelete(widget.id)}
                title="Delete widget"
                style={{ color: 'var(--danger)' }}
              >
                <Trash2 size={14} />
              </button>
            </>
          )}
        </div>
      </div>

      {isLoading ? (
        <div className="muted small" style={{ padding: '2rem 0' }}>
          Loading chart data…
        </div>
      ) : error ? (
        <div className="alert alert-error">{formatErrorForUi(error)}</div>
      ) : data ? (
        <ChartRenderer chartType={widget.chartType} result={data} height={240} />
      ) : null}
    </div>
  );
};

export const DashboardViewPage: React.FC = () => {
  const { workspaceId, dashboardId } = useParams<{ workspaceId: string; dashboardId: string }>();
  const wsId = Number(workspaceId);
  const qc = useQueryClient();
  const { notify } = useToast();

  const [builderOpen, setBuilderOpen] = useState(false);
  const [editingWidget, setEditingWidget] = useState<WidgetResponse | undefined>(undefined);

  const { data: workspacesPage } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });
  const myRole = workspacesPage?.content.find((w) => w.id === wsId)?.role ?? 'VIEWER';
  const canEdit = myRole === 'ADMIN' || myRole === 'EDITOR';

  const { data: dashboard, isLoading, error } = useQuery({
    queryKey: ['dashboard', wsId, dashboardId],
    queryFn: () => dashboardsApi.get(wsId, dashboardId!),
    enabled: Boolean(wsId && dashboardId),
  });

  const { data: datasets = [] } = useQuery({
    queryKey: ['datasets', wsId],
    queryFn: () => datasetsApi.list(wsId),
    enabled: Number.isFinite(wsId),
  });

  const saveWidget = useMutation({
    mutationFn: (payload: WidgetRequest) =>
      editingWidget
        ? widgetsApi.update(wsId, dashboardId!, editingWidget.id, payload)
        : widgetsApi.create(wsId, dashboardId!, payload),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dashboard', wsId, dashboardId] });
      qc.invalidateQueries({ queryKey: ['widgetData', wsId, dashboardId] });
      notify(editingWidget ? 'Widget updated.' : 'Widget added.', 'success');
    },
  });

  const deleteWidget = useMutation({
    mutationFn: (widgetId: string) => widgetsApi.delete(wsId, dashboardId!, widgetId),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dashboard', wsId, dashboardId] });
      qc.invalidateQueries({ queryKey: ['trash', wsId] });
      notify('Widget moved to trash (restorable for 10 hours).', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  if (isLoading) return <div className="card muted">Loading dashboard…</div>;
  if (error) return <div className="alert alert-error">{formatErrorForUi(error)}</div>;
  if (!dashboard) return null;

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <Link to={`/workspaces/${wsId}`} className="small" style={{ display: 'inline-flex', alignItems: 'center', gap: '0.3rem', marginBottom: '0.35rem' }}>
            <ArrowLeft size={14} /> Back to workspace
          </Link>
          <div className="row">
            <h1 className="page-title">{dashboard.name}</h1>
            <span className="badge badge-primary">{myRole}</span>
          </div>
          {dashboard.description && <p className="page-subtitle">{dashboard.description}</p>}
        </div>

        {canEdit && (
          <button
            type="button"
            className="btn btn-primary"
            disabled={!datasets.length}
            onClick={() => {
              setEditingWidget(undefined);
              setBuilderOpen(true);
            }}
          >
            <Plus size={16} /> Add widget
          </button>
        )}
      </div>

      {!dashboard.widgets.length ? (
        <div className="card empty-state">
          <strong>No widgets on this dashboard</strong>
          <span className="small">Add a BAR, LINE, or KPI widget to start visualizing your dataset.</span>
        </div>
      ) : (
        <div className="widget-grid">
          {dashboard.widgets.map((w) => (
            <WidgetCard
              key={w.id}
              workspaceId={wsId}
              dashboardId={dashboard.id}
              widget={w}
              canEdit={canEdit}
              onEdit={(widget) => {
                setEditingWidget(widget);
                setBuilderOpen(true);
              }}
              onDelete={(id) => {
                if (window.confirm('Move this widget to trash?')) {
                  deleteWidget.mutate(id);
                }
              }}
            />
          ))}
        </div>
      )}

      {builderOpen && (
        <WidgetBuilderModal
          workspaceId={wsId}
          datasets={datasets}
          initialWidget={editingWidget}
          onClose={() => {
            setBuilderOpen(false);
            setEditingWidget(undefined);
          }}
          onSave={async (payload) => {
            await saveWidget.mutateAsync(payload);
          }}
        />
      )}
    </div>
  );
};
