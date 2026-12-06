import React, { useState } from 'react';
import { adminApi, isSafeWebUrl } from '../api/client.js';

const EMPTY_MOVIE = {
  publicId: '',
  title: '',
  originalTitle: '',
  synopsis: '',
  releaseYear: 2025,
  releaseDate: '',
  runtimeMinutes: 120,
  genresText: '',
  language: 'English',
  ageRating: 'PG-13',
  rating: 4.5,
  posterUrl: '',
  backdropUrl: '',
  trailerUrl: '',
  director: '',
  status: 'DRAFT',
  isFeatured: false,
  adminApproved: true
};

export default function MoviesCatalogPanel({ movies, onRefresh }) {
  const [tmdbQuery, setTmdbQuery] = useState('');
  const [tmdbResults, setTmdbResults] = useState([]);
  const [form, setForm] = useState(EMPTY_MOVIE);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState('');

  async function handleTmdbSearch(e) {
    e.preventDefault();
    if (!tmdbQuery.trim()) return;
    setBusy(true);
    setFeedback('');
    try {
      const res = await adminApi.searchTmdb(tmdbQuery.trim());
      setTmdbResults(res.results || []);
    } catch (err) {
      setFeedback(`TMDB Search failed: ${err.message}`);
    } finally {
      setBusy(false);
    }
  }

  async function handleImportTmdb(tmdbId, publish) {
    setBusy(true);
    setFeedback('');
    try {
      await adminApi.importTmdb(tmdbId, { publish });
      setFeedback(`Imported TMDB #${tmdbId} (${publish ? 'Published' : 'Draft'}).`);
      setTmdbResults([]);
      await onRefresh();
    } catch (err) {
      setFeedback(`TMDB Import failed: ${err.message}`);
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveMovie(e) {
    e.preventDefault();
    setBusy(true);
    setFeedback('');
    try {
      const payload = {
        ...(form.publicId ? { publicId: form.publicId } : {}),
        title: form.title.trim(),
        originalTitle: form.originalTitle.trim() || form.title.trim(),
        synopsis: form.synopsis.trim(),
        releaseYear: Number(form.releaseYear) || 2025,
        releaseDate: form.releaseDate.trim(),
        runtimeMinutes: Number(form.runtimeMinutes) || 0,
        genres: form.genresText.split(',').map((s) => s.trim()).filter(Boolean),
        language: form.language.trim() || 'English',
        ageRating: form.ageRating.trim() || 'NR',
        rating: Number(form.rating) || 0,
        posterUrl: form.posterUrl.trim() || undefined,
        backdropUrl: form.backdropUrl.trim() || undefined,
        trailerUrl: form.trailerUrl.trim() || undefined,
        director: form.director.trim(),
        status: form.status,
        isFeatured: Boolean(form.isFeatured),
        adminApproved: Boolean(form.adminApproved)
      };
      await adminApi.saveMovie(payload);
      setForm(EMPTY_MOVIE);
      setFeedback('Movie saved to MovieOrbit catalogue.');
      await onRefresh();
    } catch (err) {
      setFeedback(`Save failed: ${err.message}`);
    } finally {
      setBusy(false);
    }
  }

  async function handleQueueDelivery(movieId) {
    setBusy(true);
    setFeedback('');
    try {
      const res = await adminApi.queueMovieDelivery(movieId);
      setFeedback(`Queued ${res.queued} personal-channel deliveries.`);
      await onRefresh();
    } catch (err) {
      setFeedback(`Queue failed: ${err.message}`);
    } finally {
      setBusy(false);
    }
  }

  function editMovie(m) {
    setForm({
      publicId: m.publicId,
      title: m.title || '',
      originalTitle: m.originalTitle || '',
      synopsis: m.synopsis || '',
      releaseYear: m.releaseYear || 2025,
      releaseDate: m.releaseDate || '',
      runtimeMinutes: m.runtimeMinutes || 0,
      genresText: (m.genres || []).join(', '),
      language: m.language || 'English',
      ageRating: m.ageRating || 'NR',
      rating: m.rating ?? 0,
      posterUrl: m.posterUrl || '',
      backdropUrl: m.backdropUrl || '',
      trailerUrl: m.trailerUrl || '',
      director: m.director || '',
      status: m.status || 'DRAFT',
      isFeatured: Boolean(m.isFeatured),
      adminApproved: Boolean(m.adminApproved)
    });
  }

  return (
    <div className="panel-stack">
      {feedback && <div className="card alert info">{feedback}</div>}

      <section className="card">
        <h3>TMDB Metadata Lookup &amp; One-Click Import</h3>
        <form onSubmit={handleTmdbSearch} className="inline-form" style={{ marginTop: 12 }}>
          <input
            type="text"
            value={tmdbQuery}
            onChange={(e) => setTmdbQuery(e.target.value)}
            placeholder="Search movie title on TMDB..."
          />
          <button type="submit" className="btn-primary" disabled={busy}>
            Search TMDB
          </button>
        </form>
        {tmdbResults.length > 0 && (
          <div className="tmdb-results">
            {tmdbResults.map((r) => (
              <div key={r.tmdbId} className="tmdb-item">
                {isSafeWebUrl(r.posterUrl) && (
                  <img src={r.posterUrl} alt={r.title} className="poster-thumb" />
                )}
                <div style={{ flex: 1 }}>
                  <strong>{r.title}</strong> ({r.releaseYear})
                  <p className="muted-copy">{r.overview || r.synopsis || ''}</p>
                </div>
                <div className="action-row">
                  <button type="button" className="btn-secondary" onClick={() => handleImportTmdb(r.tmdbId, false)}>
                    Import Draft
                  </button>
                  <button type="button" className="btn-primary" onClick={() => handleImportTmdb(r.tmdbId, true)}>
                    Import &amp; Publish
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      <div className="two-col">
        <section className="card">
          <h3>{form.publicId ? `Editing ${form.title}` : 'Add / Edit Movie'}</h3>
          <form onSubmit={handleSaveMovie} className="form-stack" style={{ marginTop: 14 }}>
            <label className="field">
              <span>Title</span>
              <input required value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
            </label>
            <div className="grid-2">
              <label className="field">
                <span>Release Year</span>
                <input
                  type="number"
                  value={form.releaseYear}
                  onChange={(e) => setForm({ ...form, releaseYear: e.target.value })}
                />
              </label>
              <label className="field">
                <span>Runtime (mins)</span>
                <input
                  type="number"
                  value={form.runtimeMinutes}
                  onChange={(e) => setForm({ ...form, runtimeMinutes: e.target.value })}
                />
              </label>
            </div>
            <label className="field">
              <span>Genres (comma separated)</span>
              <input
                value={form.genresText}
                onChange={(e) => setForm({ ...form, genresText: e.target.value })}
                placeholder="Sci-Fi, Drama, Thriller"
              />
            </label>
            <div className="grid-2">
              <label className="field">
                <span>Language</span>
                <input value={form.language} onChange={(e) => setForm({ ...form, language: e.target.value })} />
              </label>
              <label className="field">
                <span>Rating (0–5)</span>
                <input
                  type="number"
                  step="0.1"
                  min="0"
                  max="5"
                  value={form.rating}
                  onChange={(e) => setForm({ ...form, rating: e.target.value })}
                />
              </label>
            </div>
            <label className="field">
              <span>Synopsis</span>
              <textarea
                rows={3}
                value={form.synopsis}
                onChange={(e) => setForm({ ...form, synopsis: e.target.value })}
              />
            </label>
            <label className="field">
              <span>Poster URL (https)</span>
              <input value={form.posterUrl} onChange={(e) => setForm({ ...form, posterUrl: e.target.value })} />
            </label>
            <label className="field">
              <span>Director</span>
              <input value={form.director} onChange={(e) => setForm({ ...form, director: e.target.value })} />
            </label>
            <div className="grid-2">
              <label className="field">
                <span>Status</span>
                <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  <option value="DRAFT">Draft</option>
                  <option value="PUBLISHED">Published</option>
                  <option value="UNAVAILABLE">Unavailable</option>
                  <option value="ARCHIVED">Archived</option>
                </select>
              </label>
              <label className="checkbox-field">
                <input
                  type="checkbox"
                  checked={form.isFeatured}
                  onChange={(e) => setForm({ ...form, isFeatured: e.target.checked })}
                />
                <span>Featured on Home</span>
              </label>
            </div>
            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={form.adminApproved}
                onChange={(e) => setForm({ ...form, adminApproved: e.target.checked })}
              />
              <span>Lock against TMDB auto-overwrite (Admin Approved)</span>
            </label>
            <div className="action-row">
              <button type="submit" className="btn-primary" disabled={busy}>
                {form.publicId ? 'Update Movie' : 'Save Movie'}
              </button>
              {form.publicId && (
                <button type="button" className="btn-secondary" onClick={() => setForm(EMPTY_MOVIE)}>
                  Reset
                </button>
              )}
            </div>
          </form>
        </section>

        <section className="card">
          <h3>Catalogue ({movies.length})</h3>
          {movies.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>
              No movies in MongoDB yet. Search TMDB above or create one manually.
            </p>
          ) : (
            <div className="table-wrap" style={{ marginTop: 12 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Title</th>
                    <th>Status</th>
                    <th>Rating</th>
                    <th>Actions</th>
                  </tr>
                </thead>
                <tbody>
                  {movies.map((m) => (
                    <tr key={m.publicId}>
                      <td>
                        <strong>{m.title}</strong>
                        <div className="muted-copy">{m.releaseYear} · {(m.genres || []).join(', ')}</div>
                      </td>
                      <td>
                        <span className={`pill ${m.status === 'PUBLISHED' ? 'success' : 'warning'}`}>
                          {m.status}
                        </span>
                      </td>
                      <td>{Number(m.rating || 0).toFixed(1)}</td>
                      <td>
                        <div className="action-row">
                          <button type="button" className="btn-secondary small" onClick={() => editMovie(m)}>
                            Edit
                          </button>
                          <button
                            type="button"
                            className="btn-primary small"
                            onClick={() => handleQueueDelivery(m.publicId)}
                          >
                            Queue Delivery
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
