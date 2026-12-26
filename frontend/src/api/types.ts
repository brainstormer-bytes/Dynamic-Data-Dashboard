// Generated strictly from openapi_v2_6.yaml (Dynamic Data Dashboard Builder API v2.6.0)

export type ErrorCode =
  | 'VALIDATION_FAILED'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'RATE_LIMITED'
  | 'INTERNAL_ERROR';

export interface FieldError {
  field: string;
  message: string;
}

export interface ErrorResponse {
  status: number;
  error: ErrorCode;
  message: string;
  path: string;
  timestamp: string;
  fieldErrors: FieldError[];
}

export type Aggregation = 'SUM' | 'COUNT' | 'AVG' | 'MIN' | 'MAX';
export type ChartType = 'BAR' | 'LINE' | 'KPI';
export type Role = 'USER' | 'PLATFORM_ADMIN';
export type WorkspaceRole = 'ADMIN' | 'EDITOR' | 'VIEWER';
export type DataType = 'NUMBER' | 'STRING' | 'DATE';
export type DateBucket = 'DAY' | 'MONTH';
export type FilterOperator = 'EQ' | 'NEQ' | 'GT' | 'GTE' | 'LT' | 'LTE' | 'IN';
export type ExportFormat = 'CSV' | 'XLSX';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

// ---------- Auth
export interface RegisterRequest {
  email: string;
  password: string;
  displayName: string;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface UnlockRequest {
  email: string;
}

export interface ResetPasswordRequest {
  token: string;
  newPassword: string;
}

export interface UserResponse {
  id: number;
  email: string;
  displayName: string;
  role: Role;
}

export interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserResponse;
}

// ---------- Workspaces
export interface CreateWorkspaceRequest {
  name: string;
}

export interface WorkspaceResponse {
  id: number;
  name: string;
  role: WorkspaceRole;
}

export type WorkspacePage = PageResponse<WorkspaceResponse>;

export interface TransferOwnershipRequest {
  newAdminUserId: number;
}

// ---------- Members
export interface MemberResponse {
  userId: number;
  email: string;
  role: WorkspaceRole;
  joinedAt: string;
}

export interface AddMemberRequest {
  email: string;
  role: 'EDITOR' | 'VIEWER';
}

export interface UpdateMemberRoleRequest {
  role: 'EDITOR' | 'VIEWER';
}

// ---------- Trash
export interface TrashItem {
  id: string;
  type: 'DASHBOARD' | 'WIDGET';
  name: string;
  dashboardId?: string | null;
  deletedAt: string;
  purgeAt: string;
}

export interface TrashResponse {
  items: TrashItem[];
}

// ---------- Audit Logs
export type AuditAction =
  | 'CREATE'
  | 'UPDATE'
  | 'DELETE'
  | 'RESTORE'
  | 'CONFIRM_DELETE'
  | 'TRANSFER_OWNERSHIP';

export type AuditEntityType = 'WORKSPACE' | 'DASHBOARD' | 'WIDGET' | 'MEMBER' | 'DATASET';

export interface AuditLogResponse {
  id: number;
  userId: number | null;
  workspaceId: number | null;
  action: AuditAction;
  entityType: AuditEntityType;
  entityId: string;
  createdAt: string;
}

export type AuditLogPage = PageResponse<AuditLogResponse>;

// ---------- Datasets
export interface ColumnMetadata {
  key: string;
  label: string;
  dataType: DataType;
  groupable: boolean;
  filterable: boolean;
  allowedAggregations: Aggregation[];
}

export interface DatasetResponse {
  key: string;
  label: string;
  columns: ColumnMetadata[];
}

export interface DatasetCreateRequest {
  key: string;
  label: string;
  columns: ColumnMetadata[];
}

export interface ImportResult {
  datasetKey: string;
  rowsImported: number;
}

// ---------- Dashboards
export interface DashboardRequest {
  name: string;
  description?: string | null;
}

export interface DashboardSummary {
  id: string;
  workspaceId: number;
  name: string;
  description?: string | null;
  widgetCount: number;
  updatedAt: string;
}

export type DashboardPage = PageResponse<DashboardSummary>;

export interface DashboardResponse {
  id: string;
  workspaceId: number;
  name: string;
  description?: string | null;
  widgets: WidgetResponse[];
  createdAt: string;
  updatedAt: string;
}

// ---------- Widgets & Metrics
export interface WidgetPosition {
  x?: number;
  y?: number;
  w?: number;
  h?: number;
}

export interface Filter {
  field: string;
  operator: FilterOperator;
  value: string | number | Array<string | number>;
}

export interface MetricQuery {
  datasetKey: string;
  metricField: string;
  aggregation: Aggregation;
  groupByField?: string | null;
  dateBucket?: DateBucket;
  filters?: Filter[];
}

export interface WidgetRequest {
  title: string;
  chartType: ChartType;
  position?: WidgetPosition;
  query: MetricQuery;
}

export interface WidgetResponse {
  id: string;
  dashboardId: string;
  title: string;
  chartType: ChartType;
  position?: WidgetPosition;
  query: MetricQuery;
}

export interface MetricPoint {
  label: string;
  value: number;
}

export interface MetricResult {
  datasetKey: string;
  metricField: string;
  aggregation: Aggregation;
  groupByField?: string | null;
  points: MetricPoint[];
  cached: boolean;
  generatedAt?: string;
}
