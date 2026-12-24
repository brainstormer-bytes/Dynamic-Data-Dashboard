import axios from 'axios';
import type { ErrorCode, ErrorResponse, FieldError } from './types';

export class ApiError extends Error {
  readonly status: number;
  readonly code: ErrorCode;
  readonly fieldErrors: FieldError[];
  readonly retryAfterSeconds?: number;
  readonly path?: string;

  constructor(
    status: number,
    code: ErrorCode,
    message: string,
    fieldErrors: FieldError[] = [],
    retryAfterSeconds?: number,
    path?: string,
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
    this.retryAfterSeconds = retryAfterSeconds;
    this.path = path;
  }

  fieldErrorMap(): Record<string, string> {
    const map: Record<string, string> = {};
    for (const fe of this.fieldErrors) {
      map[fe.field] = fe.message;
    }
    return map;
  }
}

export function normalizeApiError(err: unknown): ApiError {
  if (err instanceof ApiError) return err;

  if (axios.isAxiosError(err)) {
    const res = err.response;
    const retryHeader = res?.headers?.['retry-after'];
    const retryAfter = retryHeader ? Number.parseInt(String(retryHeader), 10) : undefined;
    const validRetry = retryAfter !== undefined && Number.isFinite(retryAfter) ? retryAfter : undefined;

    if (res?.data && typeof res.data === 'object' && 'error' in res.data && 'message' in res.data) {
      const body = res.data as Partial<ErrorResponse>;
      return new ApiError(
        body.status ?? res.status,
        body.error ?? statusToCode(res.status),
        body.message ?? defaultMessage(res.status, validRetry),
        Array.isArray(body.fieldErrors) ? body.fieldErrors : [],
        validRetry,
        body.path,
      );
    }

    if (res) {
      return new ApiError(
        res.status,
        statusToCode(res.status),
        defaultMessage(res.status, validRetry),
        [],
        validRetry,
      );
    }

    return new ApiError(0, 'INTERNAL_ERROR', 'Unable to reach the server. Check your connection.');
  }

  if (err instanceof Error) {
    return new ApiError(0, 'INTERNAL_ERROR', err.message);
  }

  return new ApiError(0, 'INTERNAL_ERROR', 'An unexpected error occurred.');
}

function statusToCode(status: number): ErrorCode {
  switch (status) {
    case 401:
      return 'UNAUTHORIZED';
    case 403:
      return 'FORBIDDEN';
    case 404:
      return 'NOT_FOUND';
    case 409:
      return 'CONFLICT';
    case 429:
      return 'RATE_LIMITED';
    case 500:
      return 'INTERNAL_ERROR';
    default:
      return 'VALIDATION_FAILED';
  }
}

function defaultMessage(status: number, retryAfter?: number): string {
  switch (status) {
    case 400:
      return 'Please check the highlighted fields and try again.';
    case 401:
      return 'Your session has expired. Please sign in again.';
    case 403:
      return 'You do not have permission to perform this action.';
    case 404:
      return 'The requested resource was not found or you do not have access.';
    case 409:
      return 'A conflict occurred or a workspace limit has been reached.';
    case 429:
      return retryAfter
        ? `Too many requests. Please wait ${retryAfter} seconds and try again.`
        : 'Too many requests. Please wait a moment and try again.';
    case 500:
      return 'A server error occurred. Please try again shortly.';
    default:
      return 'Request failed.';
  }
}

export function formatErrorForUi(err: unknown): string {
  const apiErr = normalizeApiError(err);
  if (apiErr.status === 429 && apiErr.retryAfterSeconds) {
    return `${apiErr.message} (Retry in ${apiErr.retryAfterSeconds}s)`;
  }
  return apiErr.message;
}
