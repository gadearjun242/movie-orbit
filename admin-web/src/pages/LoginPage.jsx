import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function LoginPage() {
  const { authStatus, readiness, completeLogin } = useAuth();
  const navigate = useNavigate();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('Principal Admin');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function handleSubmit(e) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      const payload = authStatus.claimRequired
        ? { email: email.trim(), password, displayName: displayName.trim() }
        : { email: email.trim(), password };
      const res = authStatus.claimRequired
        ? await adminApi.claimAdmin(payload)
        : await adminApi.loginAdmin(payload);
      completeLogin(res.accessToken, res.admin);
      navigate('/overview', { replace: true });
    } catch (err) {
      setError(err.message || 'Authentication failed.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-screen">
      <div className="card auth-card">
        <div className="brand-lockup" style={{ justifyContent: 'center' }}>
          <div className="brand-badge">M</div>
          <div className="brand-text">
            <span className="brand-name" style={{ fontSize: '1.15rem' }}>
              Movie<span className="brand-accent">Orbit</span> Studio
            </span>
            <span className="brand-sub">Admin Control Console</span>
          </div>
        </div>

        <p className="muted-copy" style={{ textAlign: 'center' }}>
          {authStatus.claimRequired
            ? 'Set up the first administrator account for this deployment.'
            : 'Sign in to manage movies, multi-quality streams, deliveries & push alerts.'}
        </p>

        {error && <div className="card alert error">{error}</div>}

        <form onSubmit={handleSubmit} className="form-stack">
          {authStatus.claimRequired && (
            <label className="field">
              <span>Display Name</span>
              <input
                type="text"
                value={displayName}
                onChange={(e) => setDisplayName(e.target.value)}
                required
              />
            </label>
          )}
          <label className="field">
            <span>Admin Email</span>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@movieorbit.app"
              required
            />
          </label>
          <label className="field">
            <span>Password</span>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              minLength={8}
              placeholder="••••••••"
              required
            />
          </label>
          <button type="submit" className="btn-primary" disabled={busy} style={{ width: '100%', padding: '11px' }}>
            {busy ? 'Authenticating...' : authStatus.claimRequired ? 'Claim Admin Account' : 'Sign In to Studio'}
          </button>
        </form>

        <div className="sidebar-status-row" style={{ justifyContent: 'center', marginTop: 4 }}>
          <span className={`status-dot ${readiness?.status === 'ready' ? 'ok' : 'warn'}`} />
          <span className="muted-copy" style={{ fontSize: '0.73rem' }}>
            {adminApi.apiRoot}
          </span>
        </div>
      </div>
    </div>
  );
}
