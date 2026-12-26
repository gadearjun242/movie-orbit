import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';
import EmptyState from '../components/EmptyState.jsx';
import {
  IconBell,
  IconEdit,
  IconGrid,
  IconList,
  IconMovies,
  IconPlus,
  IconRefresh,
  IconSearch,
  IconStar,
  IconTrash
} from '../components/Icons.jsx';
import QualityBadge, { normalizeQuality, qualityRank } from '../components/QualityBadge.jsx';
import { MovieCardSkeletonGrid } from '../components/Skeleton.jsx';

const STATUS_FILTERS = ['ALL', 'PUBLISHED', 'DRAFT', 'UNAVAILABLE', 'ARCHIVED'];
const QUALITY_FILTERS = ['ALL', '4K', '1080p', '720p', '480p', 'MISSING'];

export default function MoviesListPage() {
  const navigate = useNavigate();
  const { refreshBadges, showToast } = useOutletContext();

  const [movies, setMovies] = useState([]);
  const [assets, setAssets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [qualityFilter, setQualityFilter] = useState('ALL');
  const [viewMode, setViewMode] = useState('grid');
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [busyId, setBusyId] = useState('');

  const loadCatalogue = useCallback(async () => {
    setLoading(true);
    try {
      const [mvRes, astRes] = await Promise.all([adminApi.listMovies(), adminApi.listAssets()]);
      setMovies(mvRes.movies || []);
      setAssets(astRes.assets || []);
      refreshBadges();
    } catch (err) {
      showToast(err.message || 'Failed to load movies.', 'error');
    } finally {
      setLoading(false);
    }
  }, [refreshBadges, showToast]);

  useEffect(() => {
    loadCatalogue();
  }, [loadCatalogue]);

  const assetsByMovieId = useMemo(() => {
    const map = new Map();
    for (const a of assets) {
      if (!a.movieId) continue;
      const list = map.get(a.movieId) || [];
      list.push(a);
      map.set(a.movieId, list);
    }
    for (const [id, list] of map.entries()) {
      list.sort((a, b) => {
        if (Boolean(a.isDefault) !== Boolean(b.isDefault)) return a.isDefault ? -1 : 1;
        return qualityRank(b.qualityLabel) - qualityRank(a.qualityLabel);
      });
    }
    return map;
  }, [assets]);

  const filteredMovies = useMemo(() => {
    const q = query.trim().toLowerCase();
    return movies.filter((m) => {
      if (statusFilter !== 'ALL' && m.status !== statusFilter) return false;
      const linked = assetsByMovieId.get(m.publicId) || [];
      if (qualityFilter === 'MISSING' && linked.length > 0) return false;
      if (qualityFilter !== 'ALL' && qualityFilter !== 'MISSING') {
        const hasQ = linked.some((a) => normalizeQuality(a.qualityLabel) === qualityFilter);
        if (!hasQ) return false;
      }
      if (!q) return true;
      return (
        (m.title || '').toLowerCase().includes(q) ||
        (m.genres || []).some((g) => g.toLowerCase().includes(q)) ||
        (m.publicId || '').toLowerCase().includes(q)
      );
    });
  }, [movies, query, statusFilter, qualityFilter, assetsByMovieId]);

  async function handleToggleStatus(movie) {
    const nextStatus = movie.status === 'PUBLISHED' ? 'DRAFT' : 'PUBLISHED';
    setBusyId(movie.publicId);
    try {
      await adminApi.saveMovie({ publicId: movie.publicId, title: movie.title, status: nextStatus });
      showToast(`${movie.title} is now ${nextStatus}.`);
      await loadCatalogue();
    } catch (err) {
      showToast(err.message || 'Status update failed.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleToggleFeatured(movie) {
    setBusyId(movie.publicId);
    try {
      await adminApi.toggleMovieFeatured(movie.publicId, !movie.isFeatured);
      showToast(`${movie.title} ${movie.isFeatured ? 'unfeatured' : 'featured in Home Hero'}.`);
      await loadCatalogue();
    } catch (err) {
      showToast(err.message || 'Featured toggle failed.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleNotifyUsers(movie) {
    setBusyId(movie.publicId);
    try {
      const res = await adminApi.notifyMovieUsers(movie.publicId);
      showToast(
        `Notified ${res.notifiedUsers ?? 0} user(s) for "${movie.title}" (${res.personalizedMatches ?? 0} interest-matched).`
      );
    } catch (err) {
      showToast(err.message || 'Could not send movie notification.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function confirmDeleteMovie() {
    if (!deleteTarget) return;
    setBusyId(deleteTarget.publicId);
    try {
      await adminApi.deleteMovie(deleteTarget.publicId);
      showToast(`Deleted "${deleteTarget.title}".`);
      setDeleteTarget(null);
      await loadCatalogue();
    } catch (err) {
      showToast(err.message || 'Delete failed.', 'error');
    } finally {
      setBusyId('');
    }
  }

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <div className="search-input-wrap">
          <IconSearch size={15} />
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search movies by title, genre, or ID..."
          />
        </div>
        <div className="action-row">
          <div className="seg-toggle" role="group" aria-label="View layout">
            <button
              type="button"
              className={viewMode === 'grid' ? 'active' : ''}
              aria-label="Grid view"
              onClick={() => setViewMode('grid')}
            >
              <IconGrid size={15} />
            </button>
            <button
              type="button"
              className={viewMode === 'table' ? 'active' : ''}
              aria-label="Table view"
              onClick={() => setViewMode('table')}
            >
              <IconList size={15} />
            </button>
          </div>
          <button type="button" className="btn-secondary small" onClick={loadCatalogue} disabled={loading}>
            <IconRefresh size={14} />
            <span>Refresh</span>
          </button>
          <button type="button" className="btn-primary small" onClick={() => navigate('/movies/new')}>
            <IconPlus size={14} />
            <span>Add Movie</span>
          </button>
        </div>
      </div>

      <div className="panel-heading-row" style={{ gap: 10 }}>
        <div className="pill-filter-row" role="tablist" aria-label="Filter movies by status">
          {STATUS_FILTERS.map((st) => (
            <button
              key={st}
              type="button"
              className={`filter-chip ${statusFilter === st ? 'active' : ''}`}
              onClick={() => setStatusFilter(st)}
            >
              {st}
            </button>
          ))}
        </div>
        <div className="pill-filter-row" aria-label="Filter movies by video quality">
          {QUALITY_FILTERS.map((qf) => (
            <button
              key={qf}
              type="button"
              className={`filter-chip ${qualityFilter === qf ? 'active' : ''}`}
              onClick={() => setQualityFilter(qf)}
            >
              {qf === 'ALL' ? 'All Qualities' : qf === 'MISSING' ? 'No Video' : qf}
            </button>
          ))}
        </div>
      </div>

      {loading ? (
        <MovieCardSkeletonGrid count={6} />
      ) : filteredMovies.length === 0 ? (
        <EmptyState
          icon={IconMovies}
          title="No matching movies"
          description="Create a movie manually and attach multiple Telegram video qualities (480p, 720p, 1080p, 4K)."
          actions={
            <>
              <button type="button" className="btn-primary small" onClick={() => navigate('/movies/new')}>
                <IconPlus size={14} />
                <span>Add Movie</span>
              </button>
              <button type="button" className="btn-secondary small" onClick={() => navigate('/ingestion')}>
                Browse Telegram Videos
              </button>
            </>
          }
        />
      ) : viewMode === 'grid' ? (
        <section className="movie-card-grid">
          {filteredMovies.map((m) => {
            const linkedList = assetsByMovieId.get(m.publicId) || [];
            const busy = busyId === m.publicId;
            return (
              <article key={m.publicId} className="card movie-admin-card">
                <div className="movie-admin-media">
                  {isSafeWebUrl(m.posterUrl) ? (
                    <img src={m.posterUrl} alt={m.title} className="movie-admin-poster" />
                  ) : (
                    <div className="movie-admin-poster placeholder">No Poster</div>
                  )}
                  <div className="movie-admin-info">
                    <div className="panel-heading-row" style={{ gap: 6, flexWrap: 'nowrap' }}>
                      <h3 style={{ fontSize: '0.98rem', fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis' }}>
                        {m.title}
                      </h3>
                      <span className={`pill ${m.status === 'PUBLISHED' ? 'success' : 'warning'}`}>
                        {m.status}
                      </span>
                    </div>
                    <p className="muted-copy mono-num" style={{ fontSize: '0.77rem' }}>
                      {m.releaseYear || '—'} · {m.runtimeMinutes || 0}m · ★ {Number(m.rating || 0).toFixed(1)}
                    </p>
                    <p className="muted-copy" style={{ fontSize: '0.77rem' }}>
                      {(m.genres || []).slice(0, 3).join(' · ') || 'No genres'}
                    </p>
                    <div className="quality-strip">
                      {linkedList.length > 0 ? (
                        linkedList.map((a) => (
                          <QualityBadge key={a.publicId} label={a.qualityLabel} isDefault={a.isDefault} compact />
                        ))
                      ) : (
                        <span className="pill warning">No Video Linked</span>
                      )}
                      {m.isFeatured && <span className="pill info">Featured</span>}
                    </div>
                  </div>
                </div>

                <div className="action-row" style={{ marginTop: 14, justifyContent: 'space-between' }}>
                  <div className="action-row">
                    <button
                      type="button"
                      className="btn-primary small"
                      onClick={() => navigate(`/movies/${m.publicId}`)}
                    >
                      <IconEdit size={13} />
                      <span>Studio</span>
                    </button>
                    <button
                      type="button"
                      className="btn-secondary small"
                      disabled={busy}
                      onClick={() => handleToggleStatus(m)}
                    >
                      {m.status === 'PUBLISHED' ? 'Unpublish' : 'Publish'}
                    </button>
                  </div>
                  <div className="action-row">
                    <button
                      type="button"
                      className={`btn-icon-sm ${m.isFeatured ? 'success' : ''}`}
                      disabled={busy}
                      title={m.isFeatured ? 'Remove from featured' : 'Feature on Home'}
                      aria-label="Toggle featured"
                      onClick={() => handleToggleFeatured(m)}
                    >
                      <IconStar size={14} filled={m.isFeatured} />
                    </button>
                    {m.status === 'PUBLISHED' && (
                      <button
                        type="button"
                        className="btn-icon-sm"
                        disabled={busy}
                        title="Send push alert to users"
                        aria-label="Notify users"
                        onClick={() => handleNotifyUsers(m)}
                      >
                        <IconBell size={14} />
                      </button>
                    )}
                    <button
                      type="button"
                      className="btn-icon-sm danger"
                      disabled={busy}
                      title="Delete movie"
                      aria-label="Delete movie"
                      onClick={() => setDeleteTarget(m)}
                    >
                      <IconTrash size={14} />
                    </button>
                  </div>
                </div>
              </article>
            );
          })}
        </section>
      ) : (
        <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>Movie</th>
                  <th>Status</th>
                  <th>Video Qualities</th>
                  <th>Year / Rating</th>
                  <th style={{ textAlign: 'right' }}>Actions</th>
                </tr>
              </thead>
              <tbody>
                {filteredMovies.map((m) => {
                  const linkedList = assetsByMovieId.get(m.publicId) || [];
                  return (
                    <tr key={m.publicId}>
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', gap: 11 }}>
                          {isSafeWebUrl(m.posterUrl) ? (
                            <img src={m.posterUrl} alt={m.title} className="poster-thumb" />
                          ) : (
                            <div className="poster-thumb" style={{ background: 'var(--surface-input)' }} />
                          )}
                          <div>
                            <strong style={{ fontSize: '0.89rem' }}>{m.title}</strong>
                            <div className="muted-copy" style={{ fontSize: '0.75rem' }}>
                              {(m.genres || []).slice(0, 3).join(', ') || '—'}
                            </div>
                          </div>
                        </div>
                      </td>
                      <td>
                        <span className={`pill ${m.status === 'PUBLISHED' ? 'success' : 'warning'}`}>
                          {m.status}
                        </span>
                      </td>
                      <td>
                        <div className="quality-strip" style={{ marginTop: 0 }}>
                          {linkedList.length > 0 ? (
                            linkedList.map((a) => (
                              <QualityBadge key={a.publicId} label={a.qualityLabel} isDefault={a.isDefault} compact />
                            ))
                          ) : (
                            <span className="muted-copy">None</span>
                          )}
                        </div>
                      </td>
                      <td className="mono-num">
                        {m.releaseYear || '—'} · ★ {Number(m.rating || 0).toFixed(1)}
                      </td>
                      <td style={{ textAlign: 'right' }}>
                        <div className="action-row" style={{ justifyContent: 'flex-end' }}>
                          <button
                            type="button"
                            className="btn-primary xsmall"
                            onClick={() => navigate(`/movies/${m.publicId}`)}
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            className="btn-icon-sm danger"
                            onClick={() => setDeleteTarget(m)}
                            aria-label="Delete movie"
                          >
                            <IconTrash size={14} />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Movie?"
        message={`Delete "${deleteTarget?.title}"? Linked Telegram video variants will be unlinked cleanly.`}
        confirmLabel="Delete Movie"
        busy={Boolean(busyId)}
        onConfirm={confirmDeleteMovie}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
