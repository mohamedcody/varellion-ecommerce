'use client';

import React, {
  createContext,
  useContext,
  useState,
  useEffect,
  useCallback,
  useMemo,
} from 'react';
import { AuthUser, LoginRequest, RegisterRequest, AuthResponse } from '@/types';
import { authService } from '@/services/auth';
import {
  setAccessToken as setApiAccessToken,
  setAccessTokenGetter,
  setOnAuthExpired,
  setTokenRefreshHandler,
} from '@/services/api';

interface AuthContextType {
  user: AuthUser | null;
  accessToken: string | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (credentials: LoginRequest) => Promise<AuthResponse>;
  register: (data: RegisterRequest) => Promise<AuthResponse>;
  loginWithGoogle: (idToken: string, password?: string) => Promise<AuthResponse>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<AuthUser | null>(null);
  const [accessToken, setAccessToken] = useState<string | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);

  // Synchronize In-Memory Access Token with central API Interceptor
  useEffect(() => {
    setAccessTokenGetter(() => accessToken);
  }, [accessToken]);

  useEffect(() => {
    setOnAuthExpired(() => {
      setApiAccessToken(null);
      setUser(null);
      setAccessToken(null);
    });

    setTokenRefreshHandler(async () => {
      try {
        const res = await authService.refreshToken();
        if (res.accessToken) {
          setApiAccessToken(res.accessToken);
          setAccessToken(res.accessToken);
          setUser({
            email: res.email,
            username: res.username,
            role: res.role || 'USER',
          });
          return res.accessToken;
        }
        return null;
      } catch (err) {
        setApiAccessToken(null);
        setUser(null);
        setAccessToken(null);
        throw err;
      }
    });
  }, []);

  /**
   * Silent Session Hydration on Initial Mount:
   * Probes GET /api/auth/session (200 OK) before calling POST /api/auth/refresh so
   * guest visitors do not generate 400/401 browser console errors on page load.
   * STRICT SECURITY: Refresh token from JSON is completely ignored; localStorage is NEVER used.
   */
  useEffect(() => {
    let isMounted = true;

    async function initSession() {
      try {
        const session = await authService.getSessionStatus();
        if (!isMounted || !session?.authenticated) {
          if (isMounted) {
            setApiAccessToken(null);
            setUser(null);
            setAccessToken(null);
          }
          return;
        }

        const res = await authService.refreshToken();
        if (isMounted && res.accessToken) {
          setApiAccessToken(res.accessToken);
          setAccessToken(res.accessToken);
          setUser({
            email: res.email,
            username: res.username,
            role: res.role || 'USER',
          });
        }
      } catch {
        // Expected for guest visitors or when backend is unreachable
        if (isMounted) {
          setApiAccessToken(null);
          setUser(null);
          setAccessToken(null);
        }
      } finally {
        if (isMounted) {
          setIsLoading(false);
        }
      }
    }

    initSession();

    return () => {
      isMounted = false;
    };
  }, []);

  /**
   * Login handler:
   * Sets in-memory user and accessToken.
   * Ignores response.refreshToken (relying solely on the HttpOnly cookie set by backend).
   */
  const login = useCallback(
    async (credentials: LoginRequest): Promise<AuthResponse> => {
      const res = await authService.login(credentials);
      setApiAccessToken(res.accessToken);
      setAccessToken(res.accessToken);
      setUser({
        email: res.email,
        username: res.username,
        role: res.role || 'USER',
      });
      return res;
    },
    []
  );

  /**
   * Register handler:
   * Backend automatically authenticates upon registration and issues tokens + HttpOnly cookie.
   * Sets in-memory user and accessToken.
   */
  const register = useCallback(
    async (data: RegisterRequest): Promise<AuthResponse> => {
      const res = await authService.register(data);
      setApiAccessToken(res.accessToken);
      setAccessToken(res.accessToken);
      setUser({
        email: res.email,
        username: res.username,
        role: res.role || 'USER',
      });
      return res;
    },
    []
  );

  /**
   * Google OAuth Login handler:
   * Passes verified Google ID Token (and optional password for account-linking challenge) to backend (/api/auth/google)
   * Sets in-memory user and accessToken.
   * Ignores response.refreshToken (relying solely on the HttpOnly cookie set by backend).
   */
  const loginWithGoogle = useCallback(
    async (idToken: string, password?: string): Promise<AuthResponse> => {
      const res = await authService.googleLogin(idToken, password);
      setApiAccessToken(res.accessToken);
      setAccessToken(res.accessToken);
      setUser({
        email: res.email,
        username: res.username,
        role: res.role || 'USER',
      });
      return res;
    },
    []
  );

  /**
   * Logout handler:
   * Informs backend to clear the HttpOnly cookie and clears in-memory state.
   */
  const logout = useCallback(async (): Promise<void> => {
    try {
      await authService.logout();
    } catch (err) {
      console.warn('[AuthContext] Backend logout failed or unreachable:', err);
    } finally {
      setApiAccessToken(null);
      setUser(null);
      setAccessToken(null);
    }
  }, []);

  const value = useMemo(
    () => ({
      user,
      accessToken,
      isAuthenticated: !!user && !!accessToken,
      isLoading,
      login,
      register,
      loginWithGoogle,
      logout,
    }),
    [user, accessToken, isLoading, login, register, loginWithGoogle, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
