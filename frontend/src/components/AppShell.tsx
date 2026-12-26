import React from 'react';
import { NavLink, useNavigate, useParams } from 'react-router-dom';
import {
  Activity,
  FolderKanban,
  LayoutDashboard,
  LogOut,
  Trash2,
  Users,
} from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  BarChart3,
  FolderKanban,
  LayoutDashboard,
  LogOut,
  ShieldCheck,
  Trash2,
  Users,
} from 'lucide-react';
import { workspacesApi } from '../api/endpoints';
import { useAuth } from '../context/AuthContext';

export const AppShell: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { workspaceId } = useParams<{ workspaceId?: string }>();
  const wsId = workspaceId ? Number(workspaceId) : undefined;

  const { data: workspacesPage } = useQuery({
    queryKey: ['workspaces', 'active'],
    queryFn: () => workspacesApi.list({ size: 50 }),
    enabled: Boolean(wsId && Number.isFinite(wsId)),
  });

  const myRole = wsId ? workspacesPage?.content.find((w) => w.id === wsId)?.role : undefined;
  const isAdmin = myRole === 'ADMIN';

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark">A</div>
          <span>Axlero Analytics</span>
        </div>

        <nav className="nav-section" aria-label="Primary navigation">
          <div className="nav-label">Platform</div>
          <NavLink to="/workspaces" end className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <FolderKanban size={17} />
            Workspaces
          </NavLink>
          {user?.role === 'PLATFORM_ADMIN' && (
            <NavLink to="/audit-logs" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
              <ShieldCheck size={17} />
              Platform Audit Log
            </NavLink>
          )}
        </nav>

        {workspaceId && (
          <nav className="nav-section" aria-label="Workspace navigation">
            <div className="nav-label">Workspace #{workspaceId}</div>
            <NavLink
              to={`/workspaces/${workspaceId}`}
              end
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <LayoutDashboard size={17} />
              Dashboards & Data
            </NavLink>
            <NavLink
              to={`/workspaces/${workspaceId}/members`}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Users size={17} />
              Members
            </NavLink>
            <NavLink
              to={`/workspaces/${workspaceId}/trash`}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Trash2 size={17} />
              Trash
            </NavLink>
            <NavLink
              to={`/workspaces/${workspaceId}/audit-logs`}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Activity size={17} />
              Audit Logs
            </NavLink>
              to={`/workspaces/${workspaceId}/explore`}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <BarChart3 size={17} />
              Explore Data
            </NavLink>
            <NavLink
              to={`/workspaces/${workspaceId}/members`}
              className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            >
              <Users size={17} />
              Members
            </NavLink>
            {isAdmin && (
              <>
                <NavLink
                  to={`/workspaces/${workspaceId}/trash`}
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Trash2 size={17} />
                  Trash
                </NavLink>
                <NavLink
                  to={`/workspaces/${workspaceId}/audit-logs`}
                  className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                >
                  <Activity size={17} />
                  Audit Logs
                </NavLink>
              </>
            )}
          </nav>
        )}

        <div className="sidebar-footer">
          <div>
            <div style={{ fontWeight: 600, fontSize: '0.88rem' }}>{user?.displayName}</div>
            <div className="muted small">{user?.email}</div>
          </div>
          <button type="button" className="btn btn-ghost btn-sm" onClick={handleLogout} style={{ justifyContent: 'flex-start' }}>
            <LogOut size={15} />
            Sign out
          </button>
        </div>
      </aside>

      <div className="main-area">
        <main className="page-content">{children}</main>
      </div>
    </div>
  );
};
