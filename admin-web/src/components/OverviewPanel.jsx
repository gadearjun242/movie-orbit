import React from 'react';

export default function OverviewPanel({
  overview,
  readiness,
  fromDate,
  toDate,
  onFromChange,
  onToChange,
  onRefresh,
  onNavigate
}) {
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
      <div className="card filter-bar">
        <div className="filter-group">
          <label className="field inline">
            <span>From</span>
            <input type="date" value={fromDate} onChange={(e) => onFromChange(e.target.value)} />
          </label>
          <label className="field inline">
            <span>To</span>
            <input type="date" value={toDate} onChange={(e) => onToChange(e.target.value)} />
          </label>
        </div>
        <button type="button" className="btn-secondary" onClick={onRefresh}>
          Refresh Metrics
        </button>
      </div>

      <section className="kpi-grid" aria-label="Catalogue and User KPIs">
        <div className="card">
          <div className="kpi-label">Published Movies</div>
          <div className="kpi-value">{kpis.publishedMovies ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Ingestion Drafts</div>
          <div className="kpi-value">{kpis.draftMovies ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Unmatched Assets</div>
          <div className="kpi-value">{kpis.unmatchedAssets ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Linked Channels</div>
          <div className="kpi-value">{kpis.linkedChannels ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Total / Active Users</div>
          <div className="kpi-value">
            {analytics.totalUsers ?? 0} / {analytics.activeUsers ?? 0}
          </div>
        </div>
        <div className="card">
          <div className="kpi-label">Unique Views</div>
          <div className="kpi-value">{analytics.totalUniqueViews ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Watch Completion</div>
          <div className="kpi-value">{analytics.completionRatePercent ?? 0}%</div>
        </div>
        <div className="card">
          <div className="kpi-label">Active Ad Campaigns</div>
          <div className="kpi-value">{kpis.activeAds ?? 0}</div>
        </div>
      </section>

      <div className="two-col">
        <section className="card">
          <h3>Popular Movies (24h Unique Views)</h3>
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
          <h3>Backend &amp; Integration Health</h3>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <button type="button" className="btn-primary" onClick={() => onNavigate('catalogue')}>
              Manage Catalogue
            </button>
            <button type="button" className="btn-secondary" onClick={() => onNavigate('ingestion')}>
              Telegram Assets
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
            <span>Telegram Bot &amp; Webhook</span>
            <span className={`pill ${integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'success' : 'warning'}`}>
              {integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'Configured' : 'Pending'}
            </span>
          </li>
          <li>
            <span>TMDB Metadata Provider</span>
            <span className={`pill ${integrations.tmdbMetadata || integrations.tmdbConfigured ? 'success' : 'warning'}`}>
              {integrations.tmdbMetadata || integrations.tmdbConfigured ? 'Configured' : 'Pending'}
            </span>
          </li>
        </ul>
      </section>
    </div>
  );
}
