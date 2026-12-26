import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Clock, RotateCcw, Trash2 } from 'lucide-react';
import { dashboardsApi, widgetsApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useToast } from '../context/ToastContext';
import type { TrashItem } from '../api/types';

function formatCountdown(purgeAtIso: string, nowMs: number): string {
  const diff = new Date(purgeAtIso).getTime() - nowMs;
  if (diff <= 0) return 'Expired';
  const totalSec = Math.floor(diff / 1000);
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  return `${h}h ${String(m).padStart(2, '0')}m ${String(s).padStart(2, '0')}s`;
}

export const TrashPage: React.FC = () => {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const wsId = Number(workspaceId);
  const qc = useQueryClient();
  const { notify } = useToast();
  const [nowMs, setNowMs] = useState(Date.now());

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), 1000);
    return () => window.clearInterval(id);
  }, []);

  const { data, isLoading, error } = useQuery({
    queryKey: ['trash', wsId],
    queryFn: () => workspacesApi.listTrash(wsId),
    enabled: Number.isFinite(wsId),
  });

  const { data: workspacesPage, isLoading: loadingWorkspaces } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });
  const myRole = workspacesPage?.content.find((w) => w.id === wsId)?.role;
  const isAdmin = myRole === 'ADMIN';

  const { data, isLoading, error } = useQuery({
    queryKey: ['trash', wsId],
    queryFn: () => workspacesApi.listTrash(wsId),
    enabled: Number.isFinite(wsId) && isAdmin,
  });

  if (!loadingWorkspaces && myRole && !isAdmin) {
    return (
      <div className="alert alert-error">
        <strong>Only the Admin can see this page.</strong>
      </div>
    );
  }

  const restoreMutation = useMutation({
    mutationFn: (item: TrashItem) => {
      if (item.type === 'DASHBOARD') {
        return dashboardsApi.restore(wsId, item.id);
      }
      if (!item.dashboardId) {
        throw new Error('Missing parent dashboardId for widget restore.');
      }
      return widgetsApi.restore(wsId, item.dashboardId, item.id);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['trash', wsId] });
      qc.invalidateQueries({ queryKey: ['dashboards', wsId] });
      notify('Item restored.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const confirmDeleteMutation = useMutation({
    mutationFn: (item: TrashItem) => {
      if (item.type === 'DASHBOARD') {
        return dashboardsApi.confirmDelete(wsId, item.id);
      }
      if (!item.dashboardId) {
        throw new Error('Missing parent dashboardId for widget permanent delete.');
      }
      return widgetsApi.confirmDelete(wsId, item.dashboardId, item.id);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['trash', wsId] });
      notify('Item permanently deleted.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Trash</h1>
          <p className="page-subtitle">
            ADMIN only. Deleted dashboards and widgets stay restorable for 10 hours before permanent removal.
          </p>
        </div>
      </div>

      {error && <div className="alert alert-error">{formatErrorForUi(error)}</div>}

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Type</th>
              <th>Name</th>
              <th>Deleted at</th>
              <th>Time remaining</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {isLoading ? (
              <tr>
                <td colSpan={5} className="muted">
                  Loading trash…
                </td>
              </tr>
            ) : !data?.items.length ? (
              <tr>
                <td colSpan={5} className="muted">
                  Trash is empty.
                </td>
              </tr>
            ) : (
              data.items.map((item) => {
                const remaining = formatCountdown(item.purgeAt, nowMs);
                const expired = remaining === 'Expired';
                return (
                  <tr key={`${item.type}-${item.id}`}>
                    <td>
                      <span className="badge">{item.type}</span>
                    </td>
                    <td>
                      <strong>{item.name}</strong>
                    </td>
                    <td className="muted small">{new Date(item.deletedAt).toLocaleString()}</td>
                    <td>
                      <span className={`badge ${expired ? 'badge-danger' : 'badge-warning'}`}>
                        <Clock size={12} /> {remaining}
                      </span>
                    </td>
                    <td>
                      <div className="row">
                        <button
                          type="button"
                          className="btn btn-sm"
                          disabled={expired || restoreMutation.isPending}
                          onClick={() => restoreMutation.mutate(item)}
                        >
                          <RotateCcw size={14} /> Restore
                        </button>
                        <button
                          type="button"
                          className="btn btn-danger btn-sm"
                          disabled={confirmDeleteMutation.isPending}
                          onClick={() => {
                            if (window.confirm(`Permanently delete "${item.name}"? This cannot be undone.`)) {
                              confirmDeleteMutation.mutate(item);
                            }
                          }}
                        >
                          <Trash2 size={14} /> Confirm delete
                        </button>
                      </div>
                    </td>
                  </tr>
                );
              })
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};
