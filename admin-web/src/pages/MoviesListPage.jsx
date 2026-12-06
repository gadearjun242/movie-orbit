import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

const STATUS_FILTERS = ['ALL', 'PUBLISHED', 'DRAFT', 'UNAVAILABLE', 'ARCHIVED'];

export default function MoviesListPage() {
  const navigate = useNavigate();
  const { refreshBadges, showToast } = useOutletContext();

  const [movies, setMovies] = useState([]);
  const [assets, setAssets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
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

  const assetByMovieId = useMemo(() => {
    const map = new Map();
    assets.forEach((a) => {
      if (a.movieId) map.set(a.movieId, a);
    });
    return map;
  }, [assets]);

  const filteredMovies = useMemo(() => {
    const q = query.trim().toLowerCase();
    return movies.filter((m) => {
      if (statusFilter !== 'ALL' && m.status !== statusFilter) return false;
      if (!q) return true;
      return (
        (m.title || '').toLowerCase().includes(q) ||
        (m.genres || []).some((g) => g.toLowerCase().includes(q)) ||
        (m.publicId || '').toLowerCase().includes(q)
      );
    });
  }, [movies, query, statusFilter]);

  async function handleToggleStatus(movie) {
    const nextStatus = movie.status === 'PUBLISHED' ? 'DRAFT' : 'PUBLISHED';
    setBusyId(movie.publicId);
    try {
      await adminApi.saveMovie({
        publicId: movie.publicId,
        title: movie.title,
        status: nextStatus
      });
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
      showToast(`${movie.title} ${movie.isFeatured ? 'removed from Featured' : 'marked as Featured'}.`);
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
        `Sent alert for "${movie.title}" to ${res.notifiedUsers ?? 0} user(s) (${res.personalizedMatches ?? 0} interest-matched).`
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
        <div className="inline-form" style={{ flex: '1 1 260px' }}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search movies by title, genre, or ID..."
          />
        </div>
        <div className="action-row">
          <button type="button" className="btn-primary" onClick={() => navigate('/movies/new')}>
            + Add Movie Manually
          </button>
          <button type="button" className="btn-secondary" onClick={loadCatalogue} disabled={loading}>
            Refresh
          </button>
        </div>
      </div>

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

      {loading ? (
        <div className="card"><p className="muted-copy">Loading movie catalogue...</p></div>
      ) : filteredMovies.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h3>No matching movies</h3>
          <p className="muted-copy" style={{ marginTop: 8 }}>
            Add a movie manually with custom poster and banner images — no IMDb verification required.
          </p>
          <div className="action-row" style={{ justifyContent: 'center', marginTop: 16 }}>
            <button type="button" className="btn-primary" onClick={() => navigate('/movies/new')}>
              Create Movie Manually
            </button>
            <button type="button" className="btn-secondary" onClick={() => navigate('/ingestion')}>
              Browse Telegram Videos
            </button>
          </div>
        </div>
      ) : (
        <section className="movie-card-grid">
          {filteredMovies.map((m) => {
            const linkedAsset = assetByMovieId.get(m.publicId);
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
                    <div className="action-row" style={{ justifyContent: 'space-between', alignItems: 'flex-start' }}>
                      <h3 style={{ fontSize: '1.05rem' }}>{m.title}</h3>
                      <span className={`pill ${m.status === 'PUBLISHED' ? 'success' : 'warning'}`}>
                        {m.status}
                      </span>
                    </div>
                    <p className="muted-copy">
                      {m.releaseYear || '—'} · {m.runtimeMinutes || 0}m · ★ {Number(m.rating || 0).toFixed(1)}
                    </p>
                    <p className="muted-copy">
                      {(m.genres || []).slice(0, 3).join(', ') || 'No genres'}
                    </p>
                    <div className="action-row" style={{ marginTop: 6 }}>
                      {linkedAsset ? (
                        <span className="pill success">Video Linked (Msg #{linkedAsset.sourceMessageId})</span>
                      ) : (
                        <span className="pill warning">No Channel Video</span>
                      )}
                      {m.isFeatured && <span className="pill info">Featured</span>}
                    </div>
                  </div>
                </div>

                <div className="action-row" style={{ marginTop: 14 }}>
                  <button
                    type="button"
                    className="btn-primary small"
                    onClick={() => navigate(`/movies/${m.publicId}`)}
                  >
                    Edit Full Details
                  </button>
                  <button
                    type="button"
                    className="btn-secondary small"
                    disabled={busy}
                    onClick={() => handleToggleStatus(m)}
                  >
                    {m.status === 'PUBLISHED' ? 'Move to Draft' : 'Publish Now'}
                  </button>
                  <button
                    type="button"
                    className="btn-secondary small"
                    disabled={busy}
                    onClick={() => handleToggleFeatured(m)}
                  >
                    {m.isFeatured ? '★ Featured' : '☆ Feature'}
                  </button>
                  {m.status === 'PUBLISHED' && (
                    <button
                      type="button"
                      className="btn-secondary small"
                      disabled={busy}
                      onClick={() => handleNotifyUsers(m)}
                    >
                      Notify Users
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn-danger small"
                    disabled={busy}
                    onClick={() => setDeleteTarget(m)}
                  >
                    Delete
                  </button>
                </div>
              </article>
            );
          })}
        </section>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Movie?"
        message={`Delete "${deleteTarget?.title}"? Any linked Telegram channel video will be unlinked cleanly.`}
        confirmLabel="Delete Movie"
        busy={Boolean(busyId)}
        onConfirm={confirmDeleteMovie}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
