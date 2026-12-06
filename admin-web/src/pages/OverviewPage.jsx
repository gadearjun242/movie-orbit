import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';

export default function OverviewPage() {
  const { readiness } = useAuth();
  const { refreshBadges, showToast } = useOutletContext();
  const navigate = useNavigate();

  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [overview, setOverview] = useState(null);
  const [loading, setLoading] = useState(true);
  const [runningRecs, setRunningRecs] = useState(false);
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

  async function handleRunQuickRecommendations() {
    setRunningRecs(true);
    try {
      const res = await adminApi.runRecommendationNotifications({
        dryRun: false,
        cooldownDays: 7,
        includeContinueWatching: true
      });
      showToast(
        `Sent ${res.sent ?? 0} personalized recommendation alert(s) (${res.fcmDispatched ?? 0} live FCM pushes).`
      );
      await loadOverview();
    } catch (err) {
      showToast(err.message || 'Could not dispatch personalized recommendations.', 'error');
    } finally {
      setRunningRecs(false);
    }
  }

  const kpis = overview?.kpis || {};
  const deliveriesSummary = overview?.deliveriesSummary || {};
  const notifSummary = overview?.notificationsSummary || {};
  const analytics = overview?.analytics || {};
  const userStats = analytics.users || {};
  const engagement = analytics.engagement || {};
  const integrations = readiness?.integrations || overview?.diagnostics || {};
  const topMovies = analytics.popularMovies || [];
  const topGenres = analytics.popularGenres || [];
  const topInterests = analytics.topUserInterests || [];
  const adPerf = analytics.ads || {};

  const maxViews = Math.max(1, ...topMovies.map((m) => m.views || m.unique24hViewers || 0));
  const maxGenreCount = Math.max(1, ...topGenres.map((g) => g.count || 0));
  const maxInterestCount = Math.max(1, ...topInterests.map((g) => g.count || 0));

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
          <button
            type="button"
            className="btn-secondary small"
            disabled={runningRecs}
            onClick={handleRunQuickRecommendations}
          >
            {runningRecs ? 'Dispatching...' : 'Send Personalized Picks'}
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
          <div className="kpi-sub">{kpis.draftMovies ?? 0} drafts pending</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/ingestion')}>
          <div className="kpi-label">Unmatched Videos</div>
          <div className="kpi-value">{kpis.unmatchedAssets ?? 0}</div>
          <div className="kpi-sub">Source Telegram channel</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/deliveries')}>
          <div className="kpi-label">Channel Deliveries</div>
          <div className="kpi-value">{deliveriesSummary.delivered ?? 0}</div>
          <div className="kpi-sub">
            {deliveriesSummary.queued ?? 0} queued · {deliveriesSummary.failed ?? 0} failed
          </div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/users')}>
          <div className="kpi-label">Total / Active Users</div>
          <div className="kpi-value">
            {userStats.totalRegistered ?? 0} / {userStats.activeLast7Days ?? 0}
          </div>
          <div className="kpi-sub">{kpis.linkedChannels ?? 0} linked channels</div>
        </button>
        <div className="card kpi-card" style={{ cursor: 'default' }}>
          <div className="kpi-label">Views &amp; Downloads</div>
          <div className="kpi-value">
            {engagement.totalViews ?? 0} / {engagement.totalDownloads ?? 0}
          </div>
          <div className="kpi-sub">{engagement.completionRatePercent ?? 0}% completion rate</div>
        </div>
        <button type="button" className="card kpi-card" onClick={() => navigate('/notifications')}>
          <div className="kpi-label">Push-Ready Devices</div>
          <div className="kpi-value">{notifSummary.registeredTokens ?? kpis.pushReadyDevices ?? 0}</div>
          <div className="kpi-sub">{notifSummary.optedInUsers ?? 0} opted-in users</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => navigate('/ads')}>
          <div className="kpi-label">Active Ad Campaigns</div>
          <div className="kpi-value">{kpis.activeAds ?? 0}</div>
          <div className="kpi-sub">{adPerf.ctrPercent ?? 0}% overall CTR</div>
        </button>
      </section>

      <div className="two-col">
        <section className="card">
          <div className="topbar">
            <h3>Popular Movies</h3>
            <span className="pill info">{topMovies.length} tracked</span>
          </div>
          {topMovies.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>No movie view telemetry recorded yet.</p>
          ) : (
            <div className="bar-list">
              {topMovies.map((m) => {
                const viewCount = m.views ?? m.unique24hViewers ?? 0;
                return (
                  <div key={m.movieId} className="bar-item">
                    <div className="bar-meta">
                      <span>{m.title}</span>
                      <span>
                        {viewCount} views · {m.downloads ?? 0} downloads
                      </span>
                    </div>
                    <div className="bar-track">
                      <div
                        className="bar-fill"
                        style={{ width: `${Math.round((viewCount / maxViews) * 100)}%` }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>

        <section className="card">
          <h3>Ad Performance &amp; Top Watch Genres</h3>
          <div className="ad-summary-row">
            <div>
              <span className="kpi-label">Impressions</span>
              <strong>{adPerf.impressions ?? 0}</strong>
            </div>
            <div>
              <span className="kpi-label">Clicks</span>
              <strong>{adPerf.clicks ?? 0}</strong>
            </div>
            <div>
              <span className="kpi-label">CTR</span>
              <strong>{adPerf.ctrPercent ?? 0}%</strong>
            </div>
          </div>
          {topGenres.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>Genre watch metrics appear once viewers stream films.</p>
          ) : (
            <div className="bar-list">
              {topGenres.map((g) => (
                <div key={g.genre} className="bar-item">
                  <div className="bar-meta">
                    <span>{g.genre}</span>
                    <span>{g.count} plays</span>
                  </div>
                  <div className="bar-track">
                    <div
                      className="bar-fill secondary"
                      style={{ width: `${Math.round(((g.count || 0) / maxGenreCount) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>

      <div className="two-col">
        <section className="card">
          <div className="topbar">
            <h3>Audience Genre Interests</h3>
            <button type="button" className="btn-secondary small" onClick={() => navigate('/notifications')}>
              Target in Push Studio
            </button>
          </div>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Used by the MovieOrbit recommendation engine to match new movies and personalized alerts.
          </p>
          {topInterests.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>
              User preference genres will appear here as viewers personalize their My Preferences settings.
            </p>
          ) : (
            <div className="bar-list">
              {topInterests.map((item) => (
                <div key={item.genre} className="bar-item">
                  <div className="bar-meta">
                    <span>{item.genre}</span>
                    <span>{item.count} user(s)</span>
                  </div>
                  <div className="bar-track">
                    <div
                      className="bar-fill"
                      style={{ width: `${Math.round(((item.count || 0) / maxInterestCount) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="card">
          <div className="topbar" style={{ marginBottom: 12 }}>
            <h3>System Health &amp; Quick Actions</h3>
            <div className="action-row">
              <button type="button" className="btn-primary small" onClick={() => navigate('/notifications')}>
                Push Studio
              </button>
              <button type="button" className="btn-secondary small" onClick={() => navigate('/deliveries')}>
                Deliveries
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
              <span>Firebase Cloud Messaging (FCM)</span>
              <span className={`pill ${integrations.fcmPush || integrations.fcmConfigured ? 'success' : 'warning'}`}>
                {integrations.fcmPush || integrations.fcmConfigured ? 'Configured' : 'In-App Only'}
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
    </div>
  );
}
