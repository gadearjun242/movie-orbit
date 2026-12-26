import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';
import {
  IconAds,
  IconBell,
  IconDeliveries,
  IconLayers,
  IconMovies,
  IconPlus,
  IconRefresh,
  IconSparkles,
  IconTelegram,
  IconUsers
} from '../components/Icons.jsx';
import QualityBadge, { normalizeQuality, qualityRank } from '../components/QualityBadge.jsx';
import { KpiSkeletonGrid } from '../components/Skeleton.jsx';

export default function OverviewPage() {
  const { readiness } = useAuth();
  const { refreshBadges, showToast } = useOutletContext();
  const navigate = useNavigate();

  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [overview, setOverview] = useState(null);
  const [assets, setAssets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [runningRecs, setRunningRecs] = useState(false);
  const [error, setError] = useState('');

  const loadOverview = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [data, astRes] = await Promise.all([
        adminApi.getOverview(fromDate, toDate),
        adminApi.listAssets().catch(() => ({ assets: [] }))
      ]);
      setOverview(data);
      setAssets(astRes.assets || []);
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

  const qualityBreakdown = useMemo(() => {
    const counts = new Map();
    for (const a of assets) {
      if (a.matchStatus !== 'LINKED' && !a.movieId) continue;
      const label = normalizeQuality(a.qualityLabel);
      counts.set(label, (counts.get(label) || 0) + 1);
    }
    return Array.from(counts.entries())
      .map(([label, count]) => ({ label, count }))
      .sort((a, b) => qualityRank(b.label) - qualityRank(a.label));
  }, [assets]);

  const linkedQualityTotal = qualityBreakdown.reduce((acc, q) => acc + q.count, 0);

  async function handleRunQuickRecommendations() {
    setRunningRecs(true);
    try {
      const res = await adminApi.runRecommendationNotifications({
        dryRun: false,
        cooldownDays: 7,
        includeContinueWatching: true
      });
      showToast(
        `Sent ${res.sent ?? 0} personalized alert(s) (${res.fcmDispatched ?? 0} live FCM pushes).`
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
  const adPerf = analytics.ads || {};

  const maxViews = Math.max(1, ...topMovies.map((m) => m.views || m.unique24hViewers || 0));
  const maxGenreCount = Math.max(1, ...topGenres.map((g) => g.count || 0));
  const maxQualityCount = Math.max(1, ...qualityBreakdown.map((q) => q.count));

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
            <IconPlus size={14} />
            <span>Add Movie</span>
          </button>
          <button
            type="button"
            className="btn-secondary small"
            disabled={runningRecs}
            onClick={handleRunQuickRecommendations}
          >
            <IconSparkles size={14} />
            <span>{runningRecs ? 'Sending...' : 'Send Picks'}</span>
          </button>
          <button type="button" className="btn-secondary small" onClick={loadOverview} disabled={loading}>
            <IconRefresh size={14} />
            <span>Refresh</span>
          </button>
        </div>
      </div>

      {loading && !overview ? (
        <KpiSkeletonGrid count={7} />
      ) : (
        <section className="kpi-grid" aria-label="Catalogue and User KPIs">
          <button type="button" className="card kpi-card" onClick={() => navigate('/movies')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Published Movies</span>
              <IconMovies size={15} />
            </div>
            <div className="kpi-value">{kpis.publishedMovies ?? 0}</div>
            <div className="kpi-sub">{kpis.draftMovies ?? 0} drafts pending</div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/movies')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Video Variants</span>
              <IconLayers size={15} />
            </div>
            <div className="kpi-value">{linkedQualityTotal}</div>
            <div className="kpi-sub">{qualityBreakdown.length} quality tiers active</div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/ingestion')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Unmatched Videos</span>
              <IconTelegram size={15} />
            </div>
            <div className="kpi-value">{kpis.unmatchedAssets ?? 0}</div>
            <div className="kpi-sub">Ready to link to movies</div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/deliveries')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Deliveries</span>
              <IconDeliveries size={15} />
            </div>
            <div className="kpi-value">{deliveriesSummary.delivered ?? 0}</div>
            <div className="kpi-sub">
              {deliveriesSummary.queued ?? 0} queued · {deliveriesSummary.failed ?? 0} failed
            </div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/users')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Users</span>
              <IconUsers size={15} />
            </div>
            <div className="kpi-value">
              {userStats.totalRegistered ?? 0}
            </div>
            <div className="kpi-sub">
              {userStats.activeLast7Days ?? 0} active · {kpis.linkedChannels ?? 0} channels
            </div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/notifications')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Push Devices</span>
              <IconBell size={15} />
            </div>
            <div className="kpi-value">{notifSummary.registeredTokens ?? kpis.pushReadyDevices ?? 0}</div>
            <div className="kpi-sub">{notifSummary.optedInUsers ?? 0} opted-in users</div>
          </button>

          <button type="button" className="card kpi-card" onClick={() => navigate('/ads')}>
            <div className="kpi-header-row">
              <span className="kpi-label">Active Ads</span>
              <IconAds size={15} />
            </div>
            <div className="kpi-value">{kpis.activeAds ?? 0}</div>
            <div className="kpi-sub">{adPerf.ctrPercent ?? 0}% overall CTR · {engagement.totalViews ?? 0} views</div>
          </button>
        </section>
      )}

      <div className="two-col">
        <section className="card">
          <div className="panel-heading-row">
            <h3 className="panel-title">
              <IconLayers size={16} />
              <span>Multi-Quality Coverage</span>
            </h3>
            <span className="pill info mono-num">{linkedQualityTotal} linked streams</span>
          </div>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Distribution of Telegram video quality variants across your published catalogue.
          </p>
          {qualityBreakdown.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 14 }}>
              Attach 480p, 720p, 1080p, or 4K videos inside any movie editor to track coverage here.
            </p>
          ) : (
            <div className="bar-list">
              {qualityBreakdown.map((item) => (
                <div key={item.label} className="bar-item">
                  <div className="bar-meta">
                    <QualityBadge label={item.label} compact />
                    <span>{item.count} stream{item.count === 1 ? '' : 's'}</span>
                  </div>
                  <div className="bar-track">
                    <div
                      className={`bar-fill ${item.label === '4K' ? 'purple' : item.label === '720p' ? 'secondary' : ''}`}
                      style={{ width: `${Math.round((item.count / maxQualityCount) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="card">
          <div className="panel-heading-row">
            <h3 className="panel-title">Popular Movies</h3>
            <span className="pill info">{topMovies.length} tracked</span>
          </div>
          {topMovies.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 14 }}>No movie view telemetry recorded yet.</p>
          ) : (
            <div className="bar-list">
              {topMovies.slice(0, 6).map((m) => {
                const viewCount = m.views ?? m.unique24hViewers ?? 0;
                return (
                  <div key={m.movieId} className="bar-item">
                    <div className="bar-meta">
                      <span>{m.title}</span>
                      <span>
                        {viewCount} views · {m.downloads ?? 0} dl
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
      </div>

      <div className="two-col">
        <section className="card">
          <div className="panel-heading-row">
            <h3 className="panel-title">Ad Performance &amp; Top Genres</h3>
            <button type="button" className="btn-secondary xsmall" onClick={() => navigate('/ads')}>
              Manage Ads
            </button>
          </div>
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
          {topGenres.length > 0 && (
            <div className="bar-list">
              {topGenres.slice(0, 5).map((g) => (
                <div key={g.genre} className="bar-item">
                  <div className="bar-meta">
                    <span>{g.genre}</span>
                    <span>{g.count} plays</span>
                  </div>
                  <div className="bar-track">
                    <div
                      className="bar-fill green"
                      style={{ width: `${Math.round(((g.count || 0) / maxGenreCount) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="card">
          <div className="panel-heading-row" style={{ marginBottom: 12 }}>
            <h3 className="panel-title">System Readiness</h3>
            <div className="action-row">
              <button type="button" className="btn-secondary xsmall" onClick={() => navigate('/notifications')}>
                Push Studio
              </button>
              <button type="button" className="btn-secondary xsmall" onClick={() => navigate('/deliveries')}>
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
              <span>Firebase Cloud Messaging</span>
              <span className={`pill ${integrations.fcmPush || integrations.fcmConfigured ? 'success' : 'warning'}`}>
                {integrations.fcmPush || integrations.fcmConfigured ? 'Active' : 'In-App Only'}
              </span>
            </li>
            <li>
              <span>Telegram Bot Webhook</span>
              <span className={`pill ${integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'success' : 'warning'}`}>
                {integrations.telegramBotWebhook || integrations.telegramBotConfigured ? 'Configured' : 'Manual/Polling'}
              </span>
            </li>
            <li>
              <span>Telegram MTProto Delivery</span>
              <span className={`pill ${integrations.telegramMtprotoBackendOnly || integrations.telegramMtprotoConfigured ? 'success' : 'warning'}`}>
                {integrations.telegramMtprotoBackendOnly || integrations.telegramMtprotoConfigured ? 'Configured' : 'Pending'}
              </span>
            </li>
            <li>
              <span>TMDB Metadata Lookup</span>
              <span className={`pill ${integrations.tmdbMetadata || integrations.tmdbConfigured ? 'success' : 'warning'}`}>
                {integrations.tmdbMetadata || integrations.tmdbConfigured ? 'Enabled' : 'Manual Mode'}
              </span>
            </li>
          </ul>
        </section>
      </div>
    </div>
  );
}
