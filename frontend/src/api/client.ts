import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios';
import { normalizeApiError } from './errors';
import { tokenStore } from './tokenStore';
import type { LoginResponse } from './types';

const baseURL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');

export const apiClient = axios.create({
  baseURL,
  headers: {
    Accept: 'application/json',
    'Content-Type': 'application/json',
  },
  withCredentials: false, // openapi_v2_6: Bearer tokens only, no cookies
});

type RetryableConfig = InternalAxiosRequestConfig & { _retry?: boolean };

const AUTH_NO_REFRESH_PATHS = [
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
  '/api/v1/auth/unlock',
  '/api/v1/auth/reset-password',
];

let refreshPromise: Promise<string | null> | null = null;
let onSessionRevoked: ((reason: 'expired' | 'revoked') => void) | null = null;

export function registerSessionRevokedHandler(handler: (reason: 'expired' | 'revoked') => void): void {
  onSessionRevoked = handler;
}

async function performSingleFlightRefresh(): Promise<string | null> {
  if (refreshPromise) return refreshPromise;

  const currentRefreshToken = tokenStore.getRefreshToken();
  if (!currentRefreshToken) return null;

  refreshPromise = axios
    .post<LoginResponse>(
      `${baseURL}/api/v1/auth/refresh`,
      { refreshToken: currentRefreshToken },
      {
        headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
        withCredentials: false,
      },
    )
    .then((res) => {
      tokenStore.saveSession(res.data);
      return res.data.accessToken;
    })
    .catch((err) => {
      const apiErr = normalizeApiError(err);
      tokenStore.clear();
      // If reuse detection or invalid refresh token returned 401/403, force sign-in
      if (apiErr.status === 401 || apiErr.status === 403) {
        onSessionRevoked?.('revoked');
      } else {
        onSessionRevoked?.('expired');
      }
      return null;
    })
    .finally(() => {
      refreshPromise = null;
    });

  return refreshPromise;
}

apiClient.interceptors.request.use((config) => {
  const token = tokenStore.getAccessToken();
  if (token && !AUTH_NO_REFRESH_PATHS.some((p) => (config.url ?? '').includes(p))) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetryableConfig | undefined;
    const url = original?.url ?? '';
    const isAuthPath = AUTH_NO_REFRESH_PATHS.some((p) => url.includes(p));

    if (error.response?.status === 401 && original && !original._retry && !isAuthPath) {
      original._retry = true;
      const newAccessToken = await performSingleFlightRefresh();
      if (newAccessToken) {
        original.headers.Authorization = `Bearer ${newAccessToken}`;
        return apiClient(original);
      }
    }

    if (error.response?.data instanceof Blob && error.response.data.type.includes('json')) {
      try {
        const text = await error.response.data.text();
        error.response.data = JSON.parse(text);
      } catch {
        // Leave blob untouched if not valid JSON
      }
    }

    return Promise.reject(normalizeApiError(error));
  },
);
