import { apiClient } from './client';
import type {
  AddMemberRequest,
  AuditLogPage,
  CreateWorkspaceRequest,
  DashboardPage,
  DashboardRequest,
  DashboardResponse,
  DatasetCreateRequest,
  DatasetResponse,
  ExportFormat,
  ImportResult,
  LoginRequest,
  LoginResponse,
  MemberResponse,
  MetricQuery,
  MetricResult,
  RefreshTokenRequest,
  RegisterRequest,
  ResetPasswordRequest,
  TransferOwnershipRequest,
  TrashResponse,
  UnlockRequest,
  UpdateMemberRoleRequest,
  UserResponse,
  WidgetRequest,
  WidgetResponse,
  WorkspacePage,
  WorkspaceResponse,
} from './types';

function parseFilename(contentDisposition?: string, fallback = 'export.csv'): string {
  if (!contentDisposition) return fallback;
  const utf8Match = /filename\*=UTF-8''([^;]+)/i.exec(contentDisposition);
  if (utf8Match?.[1]) return decodeURIComponent(utf8Match[1].replace(/["']/g, ''));
  const simpleMatch = /filename="?([^";]+)"?/i.exec(contentDisposition);
  if (simpleMatch?.[1]) return simpleMatch[1].trim();
  return fallback;
}

export const authApi = {
  register: async (body: RegisterRequest): Promise<UserResponse> =>
    (await apiClient.post<UserResponse>('/api/v1/auth/register', body)).data,

  login: async (body: LoginRequest): Promise<LoginResponse> =>
    (await apiClient.post<LoginResponse>('/api/v1/auth/login', body)).data,

  refresh: async (body: RefreshTokenRequest): Promise<LoginResponse> =>
    (await apiClient.post<LoginResponse>('/api/v1/auth/refresh', body)).data,

  logout: async (body: RefreshTokenRequest): Promise<void> => {
    await apiClient.post('/api/v1/auth/logout', body);
  },

  unlock: async (body: UnlockRequest): Promise<void> => {
    await apiClient.post('/api/v1/auth/unlock', body);
  },

  resetPassword: async (body: ResetPasswordRequest): Promise<void> => {
    await apiClient.post('/api/v1/auth/reset-password', body);
  },
};

export const workspacesApi = {
  list: async (params: { page?: number; size?: number; deleted?: boolean } = {}): Promise<WorkspacePage> =>
    (await apiClient.get<WorkspacePage>('/api/v1/workspaces', { params })).data,

  create: async (body: CreateWorkspaceRequest): Promise<WorkspaceResponse> =>
    (await apiClient.post<WorkspaceResponse>('/api/v1/workspaces', body)).data,

  delete: async (workspaceId: number, confirmName: string): Promise<void> => {
    await apiClient.delete(`/api/v1/workspaces/${workspaceId}`, { params: { confirmName } });
  },

  restore: async (workspaceId: number): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/restore`);
  },

  confirmDelete: async (workspaceId: number): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/confirm-delete`);
  },

  transferOwnership: async (workspaceId: number, body: TransferOwnershipRequest): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/transfer-ownership`, body);
  },

  listTrash: async (workspaceId: number): Promise<TrashResponse> =>
    (await apiClient.get<TrashResponse>(`/api/v1/workspaces/${workspaceId}/trash`)).data,
};

export const membersApi = {
  list: async (workspaceId: number): Promise<MemberResponse[]> =>
    (await apiClient.get<MemberResponse[]>(`/api/v1/workspaces/${workspaceId}/members`)).data,

  add: async (workspaceId: number, body: AddMemberRequest): Promise<MemberResponse> =>
    (await apiClient.post<MemberResponse>(`/api/v1/workspaces/${workspaceId}/members`, body)).data,

  updateRole: async (
    workspaceId: number,
    userId: number,
    body: UpdateMemberRoleRequest,
  ): Promise<MemberResponse> =>
    (await apiClient.put<MemberResponse>(`/api/v1/workspaces/${workspaceId}/members/${userId}`, body)).data,

  remove: async (workspaceId: number, userId: number): Promise<void> => {
    await apiClient.delete(`/api/v1/workspaces/${workspaceId}/members/${userId}`);
  },
};

export const datasetsApi = {
  list: async (workspaceId: number): Promise<DatasetResponse[]> =>
    (await apiClient.get<DatasetResponse[]>(`/api/v1/workspaces/${workspaceId}/datasets`)).data,

  create: async (workspaceId: number, body: DatasetCreateRequest): Promise<DatasetResponse> =>
    (await apiClient.post<DatasetResponse>(`/api/v1/workspaces/${workspaceId}/datasets`, body)).data,

  importCsv: async (workspaceId: number, datasetKey: string, file: File): Promise<ImportResult> => {
    const formData = new FormData();
    formData.append('file', file);
    return (
      await apiClient.post<ImportResult>(
        `/api/v1/workspaces/${workspaceId}/datasets/${encodeURIComponent(datasetKey)}/records/import`,
        formData,
        { headers: { 'Content-Type': 'multipart/form-data' } },
      )
    ).data;
  },
};

export const dashboardsApi = {
  list: async (workspaceId: number, params: { page?: number; size?: number } = {}): Promise<DashboardPage> =>
    (await apiClient.get<DashboardPage>(`/api/v1/workspaces/${workspaceId}/dashboards`, { params })).data,

  get: async (workspaceId: number, dashboardId: string): Promise<DashboardResponse> =>
    (await apiClient.get<DashboardResponse>(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}`)).data,

  create: async (workspaceId: number, body: DashboardRequest): Promise<DashboardResponse> =>
    (await apiClient.post<DashboardResponse>(`/api/v1/workspaces/${workspaceId}/dashboards`, body)).data,

  update: async (workspaceId: number, dashboardId: string, body: DashboardRequest): Promise<DashboardResponse> =>
    (await apiClient.put<DashboardResponse>(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}`, body)).data,

  delete: async (workspaceId: number, dashboardId: string): Promise<void> => {
    await apiClient.delete(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}`);
  },

  restore: async (workspaceId: number, dashboardId: string): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/restore`);
  },

  confirmDelete: async (workspaceId: number, dashboardId: string): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/confirm-delete`);
  },
};

export const widgetsApi = {
  create: async (workspaceId: number, dashboardId: string, body: WidgetRequest): Promise<WidgetResponse> =>
    (await apiClient.post<WidgetResponse>(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets`, body))
      .data,

  update: async (
    workspaceId: number,
    dashboardId: string,
    widgetId: string,
    body: WidgetRequest,
  ): Promise<WidgetResponse> =>
    (
      await apiClient.put<WidgetResponse>(
        `/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}`,
        body,
      )
    ).data,

  delete: async (workspaceId: number, dashboardId: string, widgetId: string): Promise<void> => {
    await apiClient.delete(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}`);
  },

  restore: async (workspaceId: number, dashboardId: string, widgetId: string): Promise<void> => {
    await apiClient.post(`/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}/restore`);
  },

  confirmDelete: async (workspaceId: number, dashboardId: string, widgetId: string): Promise<void> => {
    await apiClient.post(
      `/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}/confirm-delete`,
    );
  },

  getData: async (workspaceId: number, dashboardId: string, widgetId: string): Promise<MetricResult> =>
    (
      await apiClient.get<MetricResult>(
        `/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}/data`,
      )
    ).data,

  exportData: async (
    workspaceId: number,
    dashboardId: string,
    widgetId: string,
    format: ExportFormat,
  ): Promise<{ blob: Blob; filename: string }> => {
    const res = await apiClient.get<Blob>(
      `/api/v1/workspaces/${workspaceId}/dashboards/${dashboardId}/widgets/${widgetId}/export`,
      {
        params: { format },
        responseType: 'blob',
      },
    );
    const ext = format === 'XLSX' ? 'xlsx' : 'csv';
    const filename = parseFilename(res.headers['content-disposition'], `widget-${widgetId}.${ext}`);
    return { blob: res.data, filename };
  },
};

export const metricsApi = {
  query: async (workspaceId: number, body: MetricQuery): Promise<MetricResult> =>
    (await apiClient.post<MetricResult>(`/api/v1/workspaces/${workspaceId}/metrics/query`, body)).data,
};

export const auditApi = {
  listWorkspace: async (
    workspaceId: number,
    params: { entityType?: string; userId?: number; page?: number; size?: number } = {},
  ): Promise<AuditLogPage> =>
    (await apiClient.get<AuditLogPage>(`/api/v1/workspaces/${workspaceId}/audit-logs`, { params })).data,

  listPlatform: async (
    params: { entityType?: string; entityId?: string; userId?: number; page?: number; size?: number } = {},
  ): Promise<AuditLogPage> => (await apiClient.get<AuditLogPage>('/api/v1/audit-logs', { params })).data,
};
