import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';

const DELIVERY_FILTERS = ['ALL', 'QUEUED', 'DELIVERING', 'DELIVERED', 'FAILED'];

export default function DeliveriesPage() {
  const { refreshBadges, showToast } = useOutletContext();

  const [deliveries, setDeliveries] = useState([]);
  const [movies, setMovies] = useState([]);
  const [selectedMovieId, setSelectedMovieId] = useState('');
  const [stateFilter, setStateFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [delRes, mvRes] = await Promise.all([adminApi.listDeliveries(), adminApi.listMovies()]);
      setDeliveries(delRes.deliveries || []);
      setMovies(mvRes.movies || []);
      refreshBadges();
    } catch (err) {
      showToast(err.message || 'Failed to load deliveries.', 'error');
    } finally {
      setLoading(false);
    }
  }, [refreshBadges, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const movieTitleById = useMemo(() => {
    const map = new Map();
    movies.forEach((m) => map.set(m.publicId, m.title));
    return map;
  }, [movies]);

  const filteredDeliveries = useMemo(() => {
    return deliveries.filter((d) => stateFilter === 'ALL' || d.state === stateFilter);
  }, [deliveries, stateFilter]);

  const queuedCount = deliveries.filter((d) => d.state === 'QUEUED').length;
  const deliveringCount = deliveries.filter((d) => d.state === 'DELIVERING').length;
  const deliveredCount = deliveries.filter((d) => d.state === 'DELIVERED').length;
  const failedCount = deliveries.filter((d) => d.state === 'FAILED').length;

  async function handleQueueSelected() {
    if (!selectedMovieId) return;
    setBusy(true);
    try {
      const res = await adminApi.queueMovieDelivery(selectedMovieId);
      showToast(`Queued ${res.queued} channel delivery job(s).`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Queue failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleRetryOne(d) {
    setBusy(true);
    try {
      await adminApi.retryDelivery(d.userId, d.movieId);
      showToast(`Re-queued delivery for ${movieTitleById.get(d.movieId) || d.movieId}.`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Retry failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleRetryAllFailed() {
    setBusy(true);
    try {
      const res = await adminApi.retryFailedDeliveries();
      showToast(`Re-queued ${res.retried ?? 0} failed deliveries.`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Bulk retry failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="panel-stack">
      <section className="kpi-grid" aria-label="Delivery Queue Summary">
        <button type="button" className="card kpi-card" onClick={() => setStateFilter('ALL')}>
          <div className="kpi-label">Total Jobs</div>
          <div className="kpi-value">{deliveries.length}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => setStateFilter('QUEUED')}>
          <div className="kpi-label">Queued</div>
          <div className="kpi-value">{queuedCount + deliveringCount}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => setStateFilter('DELIVERED')}>
          <div className="kpi-label">Delivered</div>
          <div className="kpi-value">{deliveredCount}</div>
        </button>
        <button type="button" className="card kpi-card" onClick={() => setStateFilter('FAILED')}>
          <div className="kpi-label">Failed</div>
          <div className="kpi-value">{failedCount}</div>
        </button>
      </section>

      <div className="card filter-bar">
        <div className="action-row" style={{ flex: 1 }}>
          <select
            className="inline-select"
            value={selectedMovieId}
            onChange={(e) => setSelectedMovieId(e.target.value)}
          >
            <option value="">Select movie to queue to all connected user channels...</option>
            {movies.map((m) => (
              <option key={m.publicId} value={m.publicId}>
                {m.title} ({m.status})
              </option>
            ))}
          </select>
          <button
            type="button"
            className="btn-primary small"
            disabled={!selectedMovieId || busy}
            onClick={handleQueueSelected}
          >
            Queue Delivery
          </button>
        </div>
        <div className="action-row">
          {failedCount > 0 && (
            <button type="button" className="btn-danger small" disabled={busy} onClick={handleRetryAllFailed}>
              Retry All Failed ({failedCount})
            </button>
          )}
          <button type="button" className="btn-secondary small" onClick={loadData} disabled={loading}>
            Refresh
          </button>
        </div>
      </div>

      <div className="pill-filter-row">
        {DELIVERY_FILTERS.map((st) => (
          <button
            key={st}
            type="button"
            className={`filter-chip ${stateFilter === st ? 'active' : ''}`}
            onClick={() => setStateFilter(st)}
          >
            {st}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="card"><p className="muted-copy">Loading delivery queue...</p></div>
      ) : filteredDeliveries.length === 0 ? (
        <div className="card"><p className="muted-copy">No deliveries match this filter.</p></div>
      ) : (
        <div className="panel-stack">
          {filteredDeliveries.map((d) => (
            <article key={`${d.userId}_${d.movieId}`} className="card">
              <div className="topbar">
                <div>
                  <strong>{movieTitleById.get(d.movieId) || d.movieId}</strong>
                  <div className="muted-copy">
                    User: <code>{d.userId}</code> · Channel: <code>{d.telegramChannelId}</code> · Attempts: {d.attempts ?? 0}
                  </div>
                </div>
                <span className={`pill ${d.state === 'DELIVERED' ? 'success' : d.state === 'FAILED' ? 'error' : 'warning'}`}>
                  {d.state}
                </span>
              </div>
              {d.lastError && (
                <p className="muted-copy" style={{ marginTop: 8, color: 'var(--status-error)' }}>
                  {d.lastError}
                </p>
              )}
              {d.state !== 'DELIVERED' && (
                <div className="action-row" style={{ marginTop: 12 }}>
                  <button type="button" className="btn-secondary small" disabled={busy} onClick={() => handleRetryOne(d)}>
                    Retry Delivery
                  </button>
                </div>
              )}
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
