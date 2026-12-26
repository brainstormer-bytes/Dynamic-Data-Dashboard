import React, { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { auditApi } from '../api/endpoints';
import { auditApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';

export const AuditLogsPage: React.FC = () => {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const wsId = Number(workspaceId);
  const [entityType, setEntityType] = useState('');
  const [page, setPage] = useState(0);

  const { data, isLoading, error } = useQuery({
    queryKey: ['auditLogs', wsId, entityType, page],
    queryFn: () =>
      auditApi.listWorkspace(wsId, {
        entityType: entityType || undefined,
        page,
        size: 20,
      }),
    enabled: Number.isFinite(wsId),
  });

  const [userIdInput, setUserIdInput] = useState('');
  const [page, setPage] = useState(0);

  const parsedUserId = userIdInput.trim() ? Number(userIdInput.trim()) : undefined;
  const validUserId = parsedUserId !== undefined && Number.isFinite(parsedUserId) ? parsedUserId : undefined;

  const { data: workspacesPage, isLoading: loadingWorkspaces } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });
  const myRole = workspacesPage?.content.find((w) => w.id === wsId)?.role;
  const isAdmin = myRole === 'ADMIN';

  const { data, isLoading, error } = useQuery({
    queryKey: ['auditLogs', wsId, entityType, validUserId, page],
    queryFn: () =>
      auditApi.listWorkspace(wsId, {
        entityType: entityType || undefined,
        userId: validUserId,
        page,
        size: 20,
      }),
    enabled: Number.isFinite(wsId) && isAdmin,
  });

  if (!loadingWorkspaces && myRole && !isAdmin) {
    return (
      <div className="alert alert-error">
        <strong>Only the Admin can see this page.</strong>
      </div>
    );
  }

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Audit Logs</h1>
          <p className="page-subtitle">ADMIN only. Append-only history of workspace changes.</p>
        </div>

        <select
          className="select"
          style={{ width: 190 }}
          value={entityType}
          onChange={(e) => {
            setEntityType(e.target.value);
            setPage(0);
          }}
        >
          <option value="">All entities</option>
          <option value="WORKSPACE">WORKSPACE</option>
          <option value="DASHBOARD">DASHBOARD</option>
          <option value="WIDGET">WIDGET</option>
          <option value="MEMBER">MEMBER</option>
          <option value="DATASET">DATASET</option>
        </select>
        <div className="row-wrap">
          <select
            className="select"
            style={{ width: 170 }}
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              setPage(0);
            }}
          >
            <option value="">All entities</option>
            <option value="WORKSPACE">WORKSPACE</option>
            <option value="DASHBOARD">DASHBOARD</option>
            <option value="WIDGET">WIDGET</option>
            <option value="MEMBER">MEMBER</option>
            <option value="DATASET">DATASET</option>
          </select>
          <input
            type="number"
            className="input"
            style={{ width: 140 }}
            placeholder="User ID"
            value={userIdInput}
            onChange={(e) => {
              setUserIdInput(e.target.value);
              setPage(0);
            }}
          />
        </div>
      </div>

      {error && <div className="alert alert-error">{formatErrorForUi(error)}</div>}

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Timestamp</th>
              <th>Action</th>
              <th>Entity</th>
              <th>Entity ID</th>
              <th>User ID</th>
            </tr>
          </thead>
          <tbody>
            {isLoading ? (
              <tr>
                <td colSpan={5} className="muted">
                  Loading audit logs…
                </td>
              </tr>
            ) : !data?.content.length ? (
              <tr>
                <td colSpan={5} className="muted">
                  No audit events found.
                </td>
              </tr>
            ) : (
              data.content.map((entry) => (
                <tr key={entry.id}>
                  <td className="muted small">{new Date(entry.createdAt).toLocaleString()}</td>
                  <td>
                    <span className="badge badge-primary">{entry.action}</span>
                  </td>
                  <td>{entry.entityType}</td>
                  <td className="small" style={{ fontFamily: 'monospace' }}>
                    {entry.entityId}
                  </td>
                  <td className="muted small">{entry.userId ?? 'System'}</td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      {data && data.totalPages > 1 && (
        <div className="row-between">
          <span className="muted small">
            Page {data.page + 1} of {data.totalPages} ({data.totalElements} events)
          </span>
          <div className="row">
            <button type="button" className="btn btn-sm" disabled={page <= 0} onClick={() => setPage((p) => p - 1)}>
              Previous
            </button>
            <button
              type="button"
              className="btn btn-sm"
              disabled={page + 1 >= data.totalPages}
              onClick={() => setPage((p) => p + 1)}
            >
              Next
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
