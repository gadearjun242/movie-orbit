import React, { useState } from 'react';
import { adminApi, setAdminToken } from '../api/client.js';

export default function AdminLoginPanel({ claimRequired, onAuthenticated }) {
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const result = claimRequired
        ? await adminApi.claimAdmin({ email, password, displayName: displayName || 'Principal Admin' })
        : await adminApi.loginAdmin({ email, password });
      setAdminToken(result.accessToken);
      onAuthenticated(result.admin);
    } catch (err) {
      setError(err.message || 'Authentication failed.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-shell">
      <div className="card auth-card">
        <div className="brand-lockup" style={{ marginBottom: 16 }}>
          <div className="brand-badge">M</div>
          <span>
            Movie<span className="brand-accent">Orbit</span> Admin
          </span>
        </div>
        <h2>{claimRequired ? 'Claim Super Admin Account' : 'Administrator Sign In'}</h2>
        <p className="muted-copy" style={{ marginTop: 6, marginBottom: 18 }}>
          {claimRequired
            ? 'No administrator exists in MongoDB yet. Create your initial Super Admin credentials.'
            : 'Sign in with your administrator email and password. Sessions remain strictly in memory.'}
        </p>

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
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@movieorbit.local"
            />
          </label>
          <label className="field">
            <span>Password</span>
            <input
              type="password"
              required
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
