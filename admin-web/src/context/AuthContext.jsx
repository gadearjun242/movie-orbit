import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { adminApi, getAdminToken, setAdminToken, setUnauthorizedHandler } from '../api/client.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [adminUser, setAdminUser] = useState(null);
  const [authStatus, setAuthStatus] = useState({ claimRequired: false, envBootstrapConfigured: false });
  const [readiness, setReadiness] = useState(null);
  const [initializing, setInitializing] = useState(true);
  const [connectionError, setConnectionError] = useState('');

  const logout = useCallback(() => {
    setAdminToken('');
    setAdminUser(null);
  }, []);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setAdminUser(null);
    });
    return () => setUnauthorizedHandler(null);
  }, []);

  const refreshSystemStatus = useCallback(async () => {
    const [readyRes, statusRes] = await Promise.all([
      adminApi.fetchReadiness().catch(() => null),
      adminApi.getAuthStatus().catch(() => null)
    ]);
    if (readyRes) setReadiness(readyRes);
    if (statusRes) setAuthStatus(statusRes);
    if (!readyRes) {
      setConnectionError(`Unable to reach backend API at ${adminApi.apiRoot}.`);
    } else {
      setConnectionError('');
    }
    return { readyRes, statusRes };
  }, []);

  useEffect(() => {
    let cancelled = false;
    async function bootstrapSession() {
      await refreshSystemStatus();
      const existingToken = getAdminToken();
      if (existingToken) {
        try {
          const meRes = await adminApi.getMe();
          if (!cancelled && meRes?.admin) {
            setAdminUser(meRes.admin);
          }
        } catch {
          setAdminToken('');
          if (!cancelled) setAdminUser(null);
        }
      }
      if (!cancelled) setInitializing(false);
    }
    bootstrapSession();
    return () => {
      cancelled = true;
    };
  }, [refreshSystemStatus]);

  const login = useCallback(async ({ email, password }) => {
    const res = await adminApi.loginAdmin({ email, password });
    setAdminToken(res.accessToken);
    setAdminUser(res.admin);
    return res.admin;
  }, []);

  const claim = useCallback(async ({ email, password, displayName }) => {
    const res = await adminApi.claimAdmin({ email, password, displayName: displayName || 'Principal Admin' });
    setAdminToken(res.accessToken);
    setAdminUser(res.admin);
    setAuthStatus((prev) => ({ ...prev, claimRequired: false }));
    return res.admin;
  }, []);

  return (
    <AuthContext.Provider
      value={{
        adminUser,
        authStatus,
        readiness,
        initializing,
        connectionError,
        login,
        claim,
        logout,
        refreshSystemStatus
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}

export function ProtectedRoute({ children }) {
  const { adminUser, initializing } = useAuth();
  const location = useLocation();

  if (initializing) {
    return (
      <div className="auth-shell">
        <div className="card auth-card" style={{ textAlign: 'center' }}>
          <div className="brand-lockup" style={{ justifyContent: 'center', marginBottom: 12 }}>
            <div className="brand-badge">M</div>
            <span>
              Movie<span className="brand-accent">Orbit</span> Admin
            </span>
          </div>
          <p className="muted-copy">Verifying administrator session...</p>
        </div>
      </div>
    );
  }

  if (!adminUser) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  return children;
}

export function PublicOnlyRoute({ children }) {
  const { adminUser, initializing } = useAuth();
  const location = useLocation();

  if (initializing) {
    return (
      <div className="auth-shell">
        <div className="card auth-card" style={{ textAlign: 'center' }}>
          <p className="muted-copy">Loading MovieOrbit Admin...</p>
        </div>
      </div>
    );
  }

  if (adminUser) {
    const target = location.state?.from?.pathname
      ? `${location.state.from.pathname}${location.state.from.search || ''}`
      : '/overview';
    return <Navigate to={target} replace />;
  }

  return children;
}
