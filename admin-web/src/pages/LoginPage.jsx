import React, { useState } from 'react';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function LoginPage() {
  const { authStatus, readiness, connectionError, login, claim } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const claimRequired = Boolean(authStatus?.claimRequired);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      if (claimRequired) {
        await claim({ email, password, displayName: displayName || 'Principal Admin' });
      } else {
        await login({ email, password });
      }
    } catch (err) {
      setError(err.message || 'Authentication failed.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-shell">
      <div className="card auth-card">
        <div className="topbar" style={{ marginBottom: 16 }}>
          <div className="brand-lockup">
            <div className="brand-badge">M</div>
            <span>
              Movie<span className="brand-accent">Orbit</span> Admin
            </span>
          </div>
          <span className={`pill ${readiness?.status === 'ready' ? 'success' : 'warning'}`}>
            {readiness?.status === 'ready' ? 'API Ready' : 'Connecting'}
          </span>
        </div>

        <h2>{claimRequired ? 'Claim Super Admin Account' : 'Administrator Sign In'}</h2>
        <p className="muted-copy" style={{ marginTop: 6, marginBottom: 18 }}>
          {claimRequired
            ? 'Create the initial Super Admin credentials in MongoDB to unlock MovieOrbit management.'
            : `Sign in to manage movies, Telegram channel videos, users, and ads (${adminApi.apiRoot}).`}
        </p>

        {connectionError && <div className="alert error">{connectionError}</div>}
        {error && <div className="alert error" role="alert">{error}</div>}

        <form onSubmit={handleSubmit} className="form-stack">
          {claimRequired && (
            <label className="field">
              <span>Display Name</span>
              <input
                type="text"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                placeholder="Principal Admin"
                minLength={2}
              />
            </label>
          )}
          <label className="field">
            <span>Admin Email</span>
            <input
              type="email"
              required
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@movieorbit.app"
            />
          </label>
          <label className="field">
            <span>Password</span>
            <input
              type="password"
              required
              autoComplete={claimRequired ? 'new-password' : 'current-password'}
              minLength={8}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Minimum 8 characters"
            />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            {busy ? 'Authenticating...' : claimRequired ? 'Create Super Admin' : 'Sign In'}
          </button>
        </form>
      </div>
    </div>
  );
}
