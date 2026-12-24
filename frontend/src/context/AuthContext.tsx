import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { registerSessionRevokedHandler } from '../api/client';
import { authApi } from '../api/endpoints';
import { tokenStore } from '../api/tokenStore';
import type { LoginRequest, RegisterRequest, UserResponse } from '../api/types';

interface AuthContextValue {
  user: UserResponse | null;
  isAuthenticated: boolean;
  login: (payload: LoginRequest) => Promise<void>;
  register: (payload: RegisterRequest) => Promise<UserResponse>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserResponse | null>(() => tokenStore.getUser());

  useEffect(() => {
    registerSessionRevokedHandler((reason) => {
      setUser(null);
      if (window.location.pathname !== '/login') {
        window.location.assign(`/login?reason=${reason}`);
      }
    });
  }, []);

  const login = useCallback(async (payload: LoginRequest) => {
    const res = await authApi.login(payload);
    tokenStore.saveSession(res);
    setUser(res.user);
  }, []);

  const register = useCallback(async (payload: RegisterRequest) => {
    return authApi.register(payload);
  }, []);

  const logout = useCallback(async () => {
    const refreshToken = tokenStore.getRefreshToken();
    try {
      if (refreshToken) {
        await authApi.logout({ refreshToken });
      }
    } catch {
      // Logout is idempotent; clear local session regardless
    } finally {
      tokenStore.clear();
      setUser(null);
    }
  }, []);

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: Boolean(user && tokenStore.getRefreshToken()),
        login,
        register,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
