'use client';

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { ApiError, authApi, type AuthResponse, type AuthUser, type RegisterPayload } from './api';

const STORAGE_KEY = 'iclean.auth.v1';

interface StoredSession {
  token: string;
  user: AuthUser;
}

interface AuthContextValue {
  user: AuthUser | null;
  token: string | null;
  initializing: boolean;
  login: (email: string, password: string) => Promise<AuthUser>;
  register: (payload: RegisterPayload) => Promise<AuthUser>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readStoredSession(): StoredSession | null {
  if (typeof window === 'undefined') {
    return null;
  }
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const parsed = JSON.parse(raw) as StoredSession;
    if (!parsed?.token || !parsed?.user?.userId) {
      return null;
    }
    return parsed;
  } catch {
    return null;
  }
}

function persistSession(session: StoredSession | null) {
  if (typeof window === 'undefined') {
    return;
  }
  if (session) {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
  } else {
    window.localStorage.removeItem(STORAGE_KEY);
  }
}

function toAuthUser(response: AuthResponse | AuthUser): AuthUser {
  return {
    userId: response.userId,
    email: response.email,
    phone: response.phone,
    displayName: response.displayName,
    roles: response.roles,
  };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [token, setToken] = useState<string | null>(null);
  const [initializing, setInitializing] = useState(true);

  // Restore session from localStorage, then validate it against /api/auth/me.
  useEffect(() => {
    let cancelled = false;
    const stored = readStoredSession();
    if (!stored) {
      setInitializing(false);
      return;
    }
    setToken(stored.token);
    setUser(stored.user);
    setInitializing(false);

    authApi
      .me(stored.token)
      .then((fresh) => {
        if (cancelled) {
          return;
        }
        const nextUser = toAuthUser(fresh);
        setUser(nextUser);
        persistSession({ token: stored.token, user: nextUser });
      })
      .catch((error: unknown) => {
        if (cancelled) {
          return;
        }
        if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
          persistSession(null);
          setToken(null);
          setUser(null);
        }
        // Network errors keep the cached session so the UI stays usable offline.
      });

    return () => {
      cancelled = true;
    };
  }, []);

  const applySession = useCallback((response: AuthResponse) => {
    const nextUser = toAuthUser(response);
    setToken(response.sessionToken);
    setUser(nextUser);
    persistSession({ token: response.sessionToken, user: nextUser });
    return nextUser;
  }, []);

  const login = useCallback(
    async (email: string, password: string) => {
      const response = await authApi.login(email, password);
      return applySession(response);
    },
    [applySession],
  );

  const register = useCallback(
    async (payload: RegisterPayload) => {
      const response = await authApi.register(payload);
      return applySession(response);
    },
    [applySession],
  );

  const logout = useCallback(async () => {
    const currentToken = token;
    persistSession(null);
    setToken(null);
    setUser(null);
    if (currentToken) {
      try {
        await authApi.logout(currentToken);
      } catch {
        // Token may already be revoked or the network may be down; local sign-out still wins.
      }
    }
  }, [token]);

  const value = useMemo<AuthContextValue>(
    () => ({ user, token, initializing, login, register, logout }),
    [user, token, initializing, login, register, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return context;
}
