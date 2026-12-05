import React, { useEffect, useState } from 'react';
import { fetchBackendReadiness } from './api/client.js';

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview' },
  { id: 'catalogue', label: 'Movies & Drafts' },
  { id: 'ingestion', label: 'Telegram Ingestion' },
  { id: 'deliveries', label: 'Channel Deliveries' },
  { id: 'ads', label: 'Ad Campaigns' },
  { id: 'notifications', label: 'Notifications' },
  { id: 'analytics', label: 'Analytics' },
  { id: 'settings', label: 'System & Roles' }
];

export default function App() {
  const [activeNav, setActiveNav] = useState('overview');
  const [readiness, setReadiness] = useState(null);
  const [readinessError, setReadinessError] = useState('');

  useEffect(() => {
    let cancelled = false;
    fetchBackendReadiness()
      .then((data) => {
        if (!cancelled) {
          setReadiness(data);
          setReadinessError('');
        }
      })
      .catch(() => {
        if (!cancelled) {
          setReadinessError('Backend API is not running locally yet. Start backend on port 3000.');
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const integrations = readiness?.integrations || {};

  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <div className="brand-lockup">
          <div className="brand-badge">M</div>
          <span>
            Movie<span className="brand-accent">Orbit</span> Admin
          </span>
        </div>

        <nav className="nav-group" aria-label="Admin Navigation">
          {NAV_ITEMS.map((item) => (
            <button
              key={item.id}
              type="button"
              className={`nav-item ${activeNav === item.id ? 'active' : ''}`}
              onClick={() => setActiveNav(item.id)}
            >
              {item.label}
            </button>
          ))}
        </nav>
      </aside>

      <main className="admin-main">
        <header className="topbar">
          <div>
            <h1>{NAV_ITEMS.find((i) => i.id === activeNav)?.label}</h1>
            <p style={{ color: 'var(--text-secondary)', fontSize: '0.9rem' }}>
              MongoDB-backed control plane · Telegram MTProto credentials remain server-side only
            </p>
          </div>
          <div>
            {readiness ? (
              <span className={`pill ${readiness.status === 'ready' ? 'success' : 'warning'}`}>
                {readiness.status === 'ready' ? 'API Connected' : 'API Degraded'}
              </span>
            ) : (
              <span className="pill warning">API Offline</span>
            )}
          </div>
        </header>

        {readinessError && (
          <div className="card" role="status">
            <strong>Backend Connection Pending</strong>
            <p style={{ color: 'var(--text-secondary)', marginTop: 6 }}>{readinessError}</p>
          </div>
        )}

        <section className="kpi-grid" aria-label="Catalogue Summary">
          <div className="card">
            <div className="kpi-label">Published Movies</div>
            <div className="kpi-value">0</div>
          </div>
          <div className="card">
            <div className="kpi-label">Ingestion Drafts</div>
            <div className="kpi-value">0</div>
          </div>
          <div className="card">
            <div className="kpi-label">Linked Personal Channels</div>
            <div className="kpi-value">0</div>
          </div>
          <div className="card">
            <div className="kpi-label">Active Ad Campaigns</div>
            <div className="kpi-value">0</div>
          </div>
        </section>

        <section className="card empty-state">
          <h2>Zero Movies Configured Yet</h2>
          <p>
            MovieOrbit starts cleanly with zero fake catalogue records. Configure MongoDB,
            backend-only Telegram credentials, and TMDB in <code>backend/.env</code> to begin
            ingesting authorized titles.
          </p>
          <div style={{ display: 'flex', gap: 12, marginTop: 8, flexWrap: 'wrap' }}>
            <button type="button" className="btn-primary" onClick={() => setActiveNav('ingestion')}>
              Configure Telegram Source
            </button>
            <button type="button" className="btn-secondary" onClick={() => setActiveNav('settings')}>
              View System Health
            </button>
          </div>
        </section>

        <section className="card">
          <h3>Phase 1 Setup Checklist</h3>
          <ul className="checklist">
            <li>
              <span>MongoDB Connection (`MONGODB_URI`)</span>
              <span className={`pill ${readiness?.database?.connected ? 'success' : 'warning'}`}>
                {readiness?.database?.connected ? 'Connected' : 'Pending'}
              </span>
            </li>
            <li>
              <span>Backend-Only Telegram MTProto (`TELEGRAM_API_ID` / `API_HASH`)</span>
              <span className={`pill ${integrations.telegramMtprotoBackendOnly ? 'success' : 'warning'}`}>
                {integrations.telegramMtprotoBackendOnly ? 'Configured' : 'Pending'}
              </span>
            </li>
            <li>
              <span>Telegram Bot & Webhook (`TELEGRAM_BOT_TOKEN`)</span>
              <span className={`pill ${integrations.telegramBotWebhook ? 'success' : 'warning'}`}>
                {integrations.telegramBotWebhook ? 'Configured' : 'Pending'}
              </span>
            </li>
            <li>
              <span>TMDB Metadata Provider (`TMDB_API_KEY`)</span>
              <span className={`pill ${integrations.tmdbMetadata ? 'success' : 'warning'}`}>
                {integrations.tmdbMetadata ? 'Configured' : 'Pending'}
              </span>
            </li>
          </ul>
        </section>
      </main>
    </div>
  );
}
