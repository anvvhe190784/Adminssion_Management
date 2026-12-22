import React, { createContext, useContext, useEffect, useState } from 'react';
import {
  clearSession,
  getStoredTokens,
  saveSession,
  setSessionExpiredHandler,
} from '../api/client';
import { applicantApi, authApi } from '../api/endpoints';
import type { ApplicantResponse } from '../api/types';

interface AuthContextValue {
  user: ApplicantResponse | null;
  isAuthenticated: boolean;
  isStaff: boolean;
  isAdmin: boolean;
  login: (email: string, password: string) => Promise<ApplicantResponse>;
  register: (payload: { email: string; password: string; fullName: string; phone?: string }) => Promise<ApplicantResponse>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readStoredUser(): ApplicantResponse | null {
  try {
    const raw = localStorage.getItem('adm_user');
    return raw ? (JSON.parse(raw) as ApplicantResponse) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<ApplicantResponse | null>(() => readStoredUser());

  useEffect(() => {
    setSessionExpiredHandler(() => setUser(null));
  }, []);

  const login = async (email: string, password: string) => {
    const res = await authApi.login({ email, password });
    saveSession(res);
    setUser(res.applicant);
    return res.applicant;
  };

  const register = async (payload: { email: string; password: string; fullName: string; phone?: string }) => {
    const res = await authApi.register(payload);
    saveSession(res);
    setUser(res.applicant);
    return res.applicant;
  };

  const logout = async () => {
    const { refreshToken } = getStoredTokens();
    try {
      await authApi.logout(refreshToken);
    } catch {
      // Clear local session even if token is already expired/revoked
    } finally {
      clearSession();
      setUser(null);
    }
  };

  const refreshProfile = async () => {
    const profile = await applicantApi.me();
    localStorage.setItem('adm_user', JSON.stringify(profile));
    setUser(profile);
  };

  const isStaff = user?.role === 'ADMIN' || user?.role === 'REVIEWER';
  const isAdmin = user?.role === 'ADMIN';

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: Boolean(user),
        isStaff,
        isAdmin,
        login,
        register,
        logout,
        refreshProfile,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
