import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function OverviewPage() {
  const { readiness } = useAuth();
  const { refreshBadges } = useOutletContext();
  const navigate = useNavigate();

  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [overview, setOverview] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await adminApi.getOverview(fromDate, toDate);
      setOverview(data);
      refreshBadges();
    } catch (err) {
      setError(err.message || 'Failed to load overview metrics.');
    } finally {
      setLoading(false);
    }
  }, [fromDate, toDate, refreshBadges]);

  useEffect(() => {
    loadOverview();
  }, [loadOverview]);

  const kpis = overview?.kpis || {};
  const analytics = overview?.analytics || {};
  const integrations = readiness?.integrations || overview?.diagnostics || {};
  const topMovies = analytics.popularMovies || [];
  const topGenres = analytics.popularGenres || [];
  const adPerf = analytics.adPerformance || {};
  const maxViews = Math.max(1, ...topMovies.map((m) => m.uniqueViews || 0));
  const maxGenreScore = Math.max(1, ...topGenres.map((g) => g.score || 0));

  return (
    <div className="panel-stack">
      {error && <div className="card alert error">{error}</div>}

      <div className="card filter-bar">
        <div className="filter-group">
          <label className="field inline">
            <span>From</span>
            <input type="date" value={fromDate} onChange={(e) => setFromDate(e.target.value)} />
          </label>
          <label className="field inline">
            <span>To</span>
            <input type="date" value={toDate} onChange={(e) => setToDate(e.target.value)} />
          </label>
        </div>
        <div className="action-row">
          <button type="button" className="btn-primary small" onClick={() => navigate('/movies/new')}>
            + Add Movie
          </button>
          <button type="button" className="btn-secondary small" onClick={loadOverview} disabled={loading}>
            {loading ? 'Refreshing...' : 'Refresh'}
          </button>
        </div>
      </div>

      <section className="kpi-grid" aria-label="Catalogue and User KPIs">
        <button type="button" className="card kpi-card" onClick={() => navigate('/movies')}>
          <div className="kpi-label">Published Movies</div>
          <div className="kpi-value">{kpis.publishedMovies ?? 0}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/movies')}>
          <div className="kpi-label">Draft Movies</div>
          <div className="kpi-value">{kpis.draftMovies ?? 0}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/ingestion')}>
          <div className="kpi-label">Unmatched Assets</div>
          <div className="kpi-value">{kpis.unmatchedAssets ?? 0}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/deliveries')}>
          <div className="kpi-label">Linked Channels</div>
          <div className="kpi-value">{kpis.linkedChannels ?? 0}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/users')}>
          <div className="kpi-label">Total / Active Users</div>
          <div className="kpi-value">
            {analytics.totalUsers ?? 0} / {analytics.activeUsers ?? 0}
          </div>
        </button>
        <div className="card">
          <div className="kpi-label">Unique Views</div>
          <div className="kpi-value">{analytics.totalUniqueViews ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Watch Completion</div>
          <div className="kpi-value">{analytics.completionRatePercent ?? 0}%</div>
        </div>
        <button type="button" className="card kpi-card" onClick={() => navigate('/ads')}>
          <div className="kpi-label">Active Ad Campaigns</div>
          <div className="kpi-value">{kpis.activeAds ?? 0}</div>
        </button>
      </section>

      <div className="two-col">
        <section className="card">
          <h3>Popular Movies</h3>
          {topMovies.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>No movie view telemetry recorded yet.</p>
          ) : (
            <div className="bar-list">
              {topMovies.map((m) => (
                <div key={m.movieId} className="bar-item">
                  <div className="bar-meta">
                    <span>{m.title}</span>
                    <span>
                      {m.uniqueViews} views · {m.downloads} downloads
                    </span>
                  </div>
                  <div className="bar-track">
                    <div
                      className="bar-fill"
                      style={{ width: `${Math.round(((m.uniqueViews || 0) / maxViews) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="card">
          <h3>Popular Genres &amp; Ad Performance</h3>
          <div className="ad-summary-row">
            <div>
              <span className="kpi-label">Ad Impressions</span>
              <strong>{adPerf.impressions ?? 0}</strong>
            </div>
            <div>
              <span className="kpi-label">Ad Clicks</span>
              <strong>{adPerf.clicks ?? 0}</strong>
            </div>
            <div>
              <span className="kpi-label">CTR</span>
              <strong>{adPerf.ctrPercent ?? 0}%</strong>
            </div>
          </div>
          {topGenres.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>Genre metrics appear once viewers stream films.</p>
          ) : (
            <div className="bar-list">
              {topGenres.map((g) => (
                <div key={g.genre} className="bar-item">
                  <div className="bar-meta">
                    <span>{g.genre}</span>
                    <span>{g.score} views</span>
                  </div>
                  <div className="bar-track">
                    <div
                      className="bar-fill secondary"
                      style={{ width: `${Math.round(((g.score || 0) / maxGenreScore) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>

      <section className="card">
        <div className="topbar" style={{ marginBottom: 12 }}>
          <h3>Quick Actions &amp; System Health</h3>
          <div className="action-row">
            <button type="button" className="btn-primary small" onClick={() => navigate('/movies/new')}>
              Publish Manual Movie
            </button>
            <button type="button" className="btn-secondary small" onClick={() => navigate('/ingestion')}>
              Telegram Videos
            </button>
            <button type="button" className="btn-secondary small" onClick={() => navigate('/notifications')}>
              Send Push Alert
            </button>
          </div>
        </div>
        <ul className="checklist">
          <li>
            <span>MongoDB Database</span>
            <span className={`pill ${readiness?.database?.connected || integrations.mongoConfigured ? 'success' : 'warning'}`}>
              {readiness?.database?.connected || integrations.mongoConfigured ? 'Connected' : 'Pending'}
            </span>
          </li>
          <li>
            <span>Backend-Only Telegram MTProto</span>
            <span className={`pill ${integrations.telegramMtprotoBackendOnly || integrations.telegramMtprotoConfigured ? 'success' : 'warning'}`}>
              {integrations.telegramMtprotoBackendOnly || integrations.telegramMtprotoConfigured ? 'Configured' : 'Pending'}
            </span>
          </li>
          <li>
            <span>Telegram Bot Webhook</span>
            <span className={`pill ${integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'success' : 'warning'}`}>
              {integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'Configured' : 'Manual/Polling'}
            </span>
          </li>
          <li>
            <span>TMDB Metadata (Optional)</span>
            <span className={`pill ${integrations.tmdbMetadata || integrations.tmdbConfigured ? 'success' : 'warning'}`}>
              {integrations.tmdbMetadata || integrations.tmdbConfigured ? 'Configured' : 'Manual Mode'}
            </span>
          </li>
        </ul>
      </section>
    </div>
  );
}
