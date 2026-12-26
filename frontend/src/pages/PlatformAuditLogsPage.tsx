import React, { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { auditApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useAuth } from '../context/AuthContext';

export const PlatformAuditLogsPage: React.FC = () => {
  const { user } = useAuth();
  const [entityType, setEntityType] = useState('');
  const [entityId, setEntityId] = useState('');
  const [userIdInput, setUserIdInput] = useState('');
  const [page, setPage] = useState(0);

  const parsedUserId = userIdInput.trim() ? Number(userIdInput.trim()) : undefined;
  const validUserId = parsedUserId !== undefined && Number.isFinite(parsedUserId) ? parsedUserId : undefined;

  const isPlatformAdmin = user?.role === 'PLATFORM_ADMIN';

  const { data, isLoading, error } = useQuery({
    queryKey: ['platformAuditLogs', entityType, entityId, validUserId, page],
    queryFn: () =>
      auditApi.listPlatform({
        entityType: entityType || undefined,
        entityId: entityId.trim() || undefined,
        userId: validUserId,
        page,
        size: 20,
      }),
    enabled: isPlatformAdmin,
  });

  if (!isPlatformAdmin) {
    return (
      <div className="alert alert-error">
        <strong>Only the Platform Admin can see this page.</strong>
      </div>
    );
  }

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Platform Audit Log</h1>
          <p className="page-subtitle">Global append-only history across all workspaces (PLATFORM_ADMIN only).</p>
        </div>
      </div>

      <div className="card row-wrap">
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
          className="input"
          style={{ width: 200 }}
          placeholder="Entity ID"
          value={entityId}
          onChange={(e) => {
            setEntityId(e.target.value);
            setPage(0);
          }}
        />
        <input
          type="number"
          className="input"
          style={{ width: 150 }}
          placeholder="User ID"
          value={userIdInput}
          onChange={(e) => {
            setUserIdInput(e.target.value);
            setPage(0);
          }}
        />
      </div>

      {error && <div className="alert alert-error">{formatErrorForUi(error)}</div>}

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Timestamp</th>
              <th>Workspace</th>
              <th>Action</th>
              <th>Entity</th>
              <th>Entity ID</th>
              <th>User ID</th>
            </tr>
          </thead>
          <tbody>
            {isLoading ? (
              <tr>
                <td colSpan={6} className="muted">
                  Loading platform audit logs…
                </td>
              </tr>
            ) : !data?.content.length ? (
              <tr>
                <td colSpan={6} className="muted">
                  No audit events found.
                </td>
              </tr>
            ) : (
              data.content.map((entry) => (
                <tr key={entry.id}>
                  <td className="muted small">{new Date(entry.createdAt).toLocaleString()}</td>
                  <td className="muted small">{entry.workspaceId ?? 'Deleted'}</td>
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
