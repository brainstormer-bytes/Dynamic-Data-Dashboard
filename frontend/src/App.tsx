import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AppShell } from './components/AppShell';
import { ProtectedRoute } from './components/ProtectedRoute';
import { AuthProvider } from './context/AuthContext';
import { ToastProvider } from './context/ToastContext';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { DashboardViewPage } from './pages/DashboardViewPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';
import { LoginPage } from './pages/LoginPage';
import { MembersPage } from './pages/MembersPage';
import { ExploreDataPage } from './pages/ExploreDataPage';
import { ForgotPasswordPage } from './pages/ForgotPasswordPage';
import { LoginPage } from './pages/LoginPage';
import { MembersPage } from './pages/MembersPage';
import { PlatformAuditLogsPage } from './pages/PlatformAuditLogsPage';
import { RegisterPage } from './pages/RegisterPage';
import { ResetPasswordPage } from './pages/ResetPasswordPage';
import { TrashPage } from './pages/TrashPage';
import { WorkspaceDetailPage } from './pages/WorkspaceDetailPage';
import { WorkspacesPage } from './pages/WorkspacesPage';

const Wrapped: React.FC<{ children: React.ReactNode }> = ({ children }) => (
  <ProtectedRoute>
    <AppShell>{children}</AppShell>
  </ProtectedRoute>
);

export const App: React.FC = () => {
  return (
    <ToastProvider>
      <AuthProvider>
        <BrowserRouter>
          <Routes>
            <Route path="/login" element={<LoginPage />} />
            <Route path="/register" element={<RegisterPage />} />
            <Route path="/forgot-password" element={<ForgotPasswordPage />} />
            <Route path="/reset-password" element={<ResetPasswordPage />} />

            <Route
              path="/workspaces"
              element={
                <Wrapped>
                  <WorkspacesPage />
                </Wrapped>
              }
            />
            <Route
              path="/audit-logs"
              element={
                <Wrapped>
                  <PlatformAuditLogsPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId"
              element={
                <Wrapped>
                  <WorkspaceDetailPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId/explore"
              element={
                <Wrapped>
                  <ExploreDataPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId/dashboards/:dashboardId"
              element={
                <Wrapped>
                  <DashboardViewPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId/members"
              element={
                <Wrapped>
                  <MembersPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId/trash"
              element={
                <Wrapped>
                  <TrashPage />
                </Wrapped>
              }
            />
            <Route
              path="/workspaces/:workspaceId/audit-logs"
              element={
                <Wrapped>
                  <AuditLogsPage />
                </Wrapped>
              }
            />

            <Route path="*" element={<Navigate to="/workspaces" replace />} />
          </Routes>
        </BrowserRouter>
      </AuthProvider>
    </ToastProvider>
  );
};

export default App;
