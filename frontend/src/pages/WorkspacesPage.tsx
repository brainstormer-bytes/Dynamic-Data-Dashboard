import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { FolderPlus, RotateCcw, Trash2, ArrowRight } from 'lucide-react';
import { workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useToast } from '../context/ToastContext';
import type { WorkspaceResponse } from '../api/types';

export const WorkspacesPage: React.FC = () => {
  const qc = useQueryClient();
  const { notify } = useToast();

  const [tab, setTab] = useState<'active' | 'deleted'>('active');
  const [newName, setNewName] = useState('');
  const [deleting, setDeleting] = useState<WorkspaceResponse | null>(null);
  const [confirmName, setConfirmName] = useState('');

  const { data, isLoading, error } = useQuery({
    queryKey: ['workspaces', tab],
    queryFn: () => workspacesApi.list({ deleted: tab === 'deleted', size: 50 }),
  });

  const createMutation = useMutation({
    mutationFn: (name: string) => workspacesApi.create({ name }),
    onSuccess: () => {
      setNewName('');
      qc.invalidateQueries({ queryKey: ['workspaces'] });
      notify('Workspace created.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const deleteMutation = useMutation({
    mutationFn: ({ id, name }: { id: number; name: string }) => workspacesApi.delete(id, name),
    onSuccess: () => {
      setDeleting(null);
      setConfirmName('');
      qc.invalidateQueries({ queryKey: ['workspaces'] });
      notify('Workspace moved to trash (restorable for 10 hours).', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const restoreMutation = useMutation({
    mutationFn: (id: number) => workspacesApi.restore(id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['workspaces'] });
      notify('Workspace restored.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const confirmDeleteMutation = useMutation({
    mutationFn: (id: number) => workspacesApi.confirmDelete(id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['workspaces'] });
      notify('Workspace permanently deleted.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const handleCreate = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = newName.trim();
    if (!trimmed) return;
    createMutation.mutate(trimmed);
  };

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Workspaces</h1>
          <p className="page-subtitle">Each user can create up to 5 workspaces. Select a workspace to manage dashboards.</p>
        </div>

        <form onSubmit={handleCreate} className="row">
          <input
            className="input"
            placeholder="New workspace name"
            maxLength={100}
            value={newName}
            onChange={(e) => setNewName(e.target.value)}
            style={{ width: 230 }}
          />
          <button type="submit" className="btn btn-primary" disabled={createMutation.isPending || !newName.trim()}>
            <FolderPlus size={16} />
            Create
          </button>
        </form>
      </div>

      <div className="row">
        <button
          type="button"
          className={`btn btn-sm ${tab === 'active' ? 'btn-primary' : ''}`}
          onClick={() => setTab('active')}
        >
          Active
        </button>
        <button
          type="button"
          className={`btn btn-sm ${tab === 'deleted' ? 'btn-primary' : ''}`}
          onClick={() => setTab('deleted')}
        >
          Pending deletion
        </button>
      </div>

      {error && <div className="alert alert-error">{formatErrorForUi(error)}</div>}

      {isLoading ? (
        <div className="card muted">Loading workspaces…</div>
      ) : !data?.content.length ? (
        <div className="card empty-state">
          <strong>{tab === 'active' ? 'No workspaces yet' : 'No workspaces pending deletion'}</strong>
          <span className="small">
            {tab === 'active'
              ? 'Create a workspace above to start building dashboards.'
              : 'Deleted workspaces appear here for 10 hours before permanent removal.'}
          </span>
        </div>
      ) : (
        <div className="grid-cards">
          {data.content.map((ws) => (
            <div key={ws.id} className="card stack" style={{ justifyContent: 'space-between' }}>
              <div className="row-between">
                <strong style={{ fontSize: '1.05rem' }}>{ws.name}</strong>
                <span className={`badge ${ws.role === 'ADMIN' ? 'badge-primary' : ''}`}>{ws.role}</span>
              </div>
              <div className="muted small">Workspace ID: {ws.id}</div>
              {tab === 'active' ? (
                <div className="row-between" style={{ paddingTop: '0.35rem' }}>
                  <Link to={`/workspaces/${ws.id}`} className="btn btn-primary btn-sm">
                    Open <ArrowRight size={14} />
                  </Link>
                  {ws.role === 'ADMIN' && (
                    <button
                      type="button"
                      className="btn btn-danger-outline btn-sm"
                      onClick={() => {
                        setDeleting(ws);
                        setConfirmName('');
                      }}
                    >
                      <Trash2 size={14} /> Delete
                    </button>
                  )}
                </div>
              ) : (
                <div className="row">
                  <button
                    type="button"
                    className="btn btn-sm"
                    onClick={() => restoreMutation.mutate(ws.id)}
                    disabled={restoreMutation.isPending}
                  >
                    <RotateCcw size={14} /> Restore
                  </button>
                  <button
                    type="button"
                    className="btn btn-danger btn-sm"
                    onClick={() => {
                      if (window.confirm(`Permanently delete "${ws.name}"? This cannot be undone.`)) {
                        confirmDeleteMutation.mutate(ws.id);
                      }
                    }}
                    disabled={confirmDeleteMutation.isPending}
                  >
                    Confirm delete
                  </button>
                </div>
              )}
            </div>
          ))}
        </div>
      )}

      {deleting && (
        <div className="modal-backdrop" role="dialog" aria-modal="true" aria-label="Delete workspace">
          <div className="modal">
            <h2 style={{ margin: 0, fontSize: '1.15rem' }}>Delete workspace</h2>
            <p className="muted small" style={{ margin: 0 }}>
              Type <strong>{deleting.name}</strong> to confirm soft deletion. You can restore it within 10 hours.
            </p>
            <input
              className="input"
              value={confirmName}
              onChange={(e) => setConfirmName(e.target.value)}
              placeholder={deleting.name}
            />
            <div className="row" style={{ justifyContent: 'flex-end' }}>
              <button type="button" className="btn" onClick={() => setDeleting(null)}>
                Cancel
              </button>
              <button
                type="button"
                className="btn btn-danger"
                disabled={confirmName !== deleting.name || deleteMutation.isPending}
                onClick={() => deleteMutation.mutate({ id: deleting.id, name: confirmName })}
              >
                Delete workspace
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
