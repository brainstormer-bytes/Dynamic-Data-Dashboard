import React, { useState } from 'react';
import { useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Crown, Trash2, UserPlus } from 'lucide-react';
import { membersApi, workspacesApi } from '../api/endpoints';
import { formatErrorForUi } from '../api/errors';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';

export const MembersPage: React.FC = () => {
  const { workspaceId } = useParams<{ workspaceId: string }>();
  const wsId = Number(workspaceId);
  const { user } = useAuth();
  const { notify } = useToast();
  const qc = useQueryClient();

  const [email, setEmail] = useState('');
  const [role, setRole] = useState<'EDITOR' | 'VIEWER'>('VIEWER');

  const { data: workspacesPage } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
  });
  const myRole = workspacesPage?.content.find((w) => w.id === wsId)?.role ?? 'VIEWER';
  const isAdmin = myRole === 'ADMIN';

  const { data: members = [], isLoading, error } = useQuery({
    queryKey: ['members', wsId],
    queryFn: () => membersApi.list(wsId),
    enabled: Number.isFinite(wsId),
  });

  const addMutation = useMutation({
    mutationFn: () => membersApi.add(wsId, { email: email.trim(), role }),
    onSuccess: () => {
      setEmail('');
      qc.invalidateQueries({ queryKey: ['members', wsId] });
      notify('Member added.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const updateRoleMutation = useMutation({
    mutationFn: ({ userId, nextRole }: { userId: number; nextRole: 'EDITOR' | 'VIEWER' }) =>
      membersApi.updateRole(wsId, userId, { role: nextRole }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['members', wsId] });
      notify('Member role updated.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const removeMutation = useMutation({
    mutationFn: (userId: number) => membersApi.remove(wsId, userId),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['members', wsId] });
      notify('Member removed.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  const transferMutation = useMutation({
    mutationFn: (newAdminUserId: number) => workspacesApi.transferOwnership(wsId, { newAdminUserId }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['members', wsId] });
      qc.invalidateQueries({ queryKey: ['workspaces'] });
      notify('Ownership transferred. You are now EDITOR.', 'success');
    },
    onError: (err) => notify(formatErrorForUi(err), 'error'),
  });

  return (
    <div className="stack" style={{ gap: '1.25rem' }}>
      <div className="page-header">
        <div>
          <h1 className="page-title">Members</h1>
          <p className="page-subtitle">Up to 15 members per workspace (including the single ADMIN).</p>
        </div>
        <span className="badge badge-primary">Your role: {myRole}</span>
      </div>

      {isAdmin && (
        <form
          className="card row-wrap"
          onSubmit={(e) => {
            e.preventDefault();
            if (!email.trim()) return;
            addMutation.mutate();
          }}
        >
          <input
            type="email"
            className="input"
            placeholder="Registered user email"
            required
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            style={{ flex: 1, minWidth: 220 }}
          />
          <select
            className="select"
            value={role}
            onChange={(e) => setRole(e.target.value as 'EDITOR' | 'VIEWER')}
            style={{ width: 150 }}
          >
            <option value="VIEWER">VIEWER</option>
            <option value="EDITOR">EDITOR</option>
          </select>
          <button type="submit" className="btn btn-primary" disabled={addMutation.isPending}>
            <UserPlus size={15} /> Add member
          </button>
        </form>
      )}

      {error && <div className="alert alert-error">{formatErrorForUi(error)}</div>}

      <div className="table-wrap">
        <table>
          <thead>
            <tr>
              <th>Email</th>
              <th>Role</th>
              <th>Joined</th>
              {isAdmin && <th>Actions</th>}
            </tr>
          </thead>
          <tbody>
            {isLoading ? (
              <tr>
                <td colSpan={4} className="muted">
                  Loading members…
                </td>
              </tr>
            ) : (
              members.map((m) => (
                <tr key={m.userId}>
                  <td>
                    {m.email} {m.userId === user?.id && <span className="badge">You</span>}
                  </td>
                  <td>
                    {isAdmin && m.role !== 'ADMIN' ? (
                      <select
                        className="select"
                        style={{ width: 130 }}
                        value={m.role}
                        onChange={(e) =>
                          updateRoleMutation.mutate({
                            userId: m.userId,
                            nextRole: e.target.value as 'EDITOR' | 'VIEWER',
                          })
                        }
                      >
                        <option value="VIEWER">VIEWER</option>
                        <option value="EDITOR">EDITOR</option>
                      </select>
                    ) : (
                      <span className={`badge ${m.role === 'ADMIN' ? 'badge-primary' : ''}`}>{m.role}</span>
                    )}
                  </td>
                  <td className="muted small">{new Date(m.joinedAt).toLocaleString()}</td>
                  {isAdmin && (
                    <td>
                      {m.role !== 'ADMIN' ? (
                        <div className="row">
                          <button
                            type="button"
                            className="btn btn-sm"
                            onClick={() => {
                              if (
                                window.confirm(
                                  `Transfer ADMIN ownership to ${m.email}? You will become EDITOR immediately.`,
                                )
                              ) {
                                transferMutation.mutate(m.userId);
                              }
                            }}
                          >
                            <Crown size={14} /> Make Admin
                          </button>
                          <button
                            type="button"
                            className="btn btn-danger-outline btn-sm"
                            onClick={() => {
                              if (window.confirm(`Remove ${m.email} from this workspace?`)) {
                                removeMutation.mutate(m.userId);
                              }
                            }}
                          >
                            <Trash2 size={14} />
                          </button>
                        </div>
                      ) : (
                        <span className="muted small">Owner</span>
                      )}
                    </td>
                  )}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
};
