import type { LoginResponse, UserResponse } from './types';

const ACCESS_KEY = 'axlero.accessToken';
const REFRESH_KEY = 'axlero.refreshToken';
const USER_KEY = 'axlero.user';

let inMemoryAccessToken: string | null = sessionStorage.getItem(ACCESS_KEY);

export const tokenStore = {
  getAccessToken(): string | null {
    return inMemoryAccessToken ?? sessionStorage.getItem(ACCESS_KEY);
  },

  getRefreshToken(): string | null {
    return localStorage.getItem(REFRESH_KEY);
  },

  getUser(): UserResponse | null {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as UserResponse;
    } catch {
      return null;
    }
  },

  saveSession(login: LoginResponse): void {
    inMemoryAccessToken = login.accessToken;
    sessionStorage.setItem(ACCESS_KEY, login.accessToken);
    localStorage.setItem(REFRESH_KEY, login.refreshToken);
    localStorage.setItem(USER_KEY, JSON.stringify(login.user));
  },

  clear(): void {
    inMemoryAccessToken = null;
    sessionStorage.removeItem(ACCESS_KEY);
    localStorage.removeItem(REFRESH_KEY);
    localStorage.removeItem(USER_KEY);
  },
};
