import React, { createContext, useContext, useEffect, useState } from 'react';
import { authApi, getStoredSession, setStoredSession } from '../api/client';
import type { AuthSession, Department, Role } from '../types';

interface AuthContextValue {
  session: AuthSession | null;
  login: (username: string, password: string) => Promise<AuthSession>;
  logout: () => Promise<void>;
  hasRole: (...roles: Role[]) => boolean;
  hasDepartment: (...depts: Department[]) => boolean;
  isAdmin: () => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [session, setSession] = useState<AuthSession | null>(() => getStoredSession());

  useEffect(() => {
    setStoredSession(session);
  }, [session]);

  const login = async (username: string, password: string) => {
    const res = await authApi.login(username, password);
    setSession(res);
    setStoredSession(res);
    return res;
  };

  const logout = async () => {
    try {
      if (session?.token) {
        await authApi.logout();
      }
    } catch {
      // ignore network failure during logout
    } finally {
      setSession(null);
      setStoredSession(null);
    }
  };

  const isAdmin = () => session?.role === 'ADMIN';

  const hasRole = (...roles: Role[]) => {
    if (!session?.role) return false;
    return roles.includes(session.role);
  };

  const hasDepartment = (...depts: Department[]) => {
    if (!session) return false;
    if (session.role === 'ADMIN' || session.department === 'ALL') return true;
    return depts.includes(session.department);
  };

  return (
    <AuthContext.Provider value={{ session, login, logout, hasRole, hasDepartment, isAdmin }}>
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
