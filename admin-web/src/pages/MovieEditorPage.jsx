import React, { useEffect, useState } from 'react';
import { useNavigate, useOutletContext, useParams, useSearchParams } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

const QUICK_GENRES = ['Action', 'Sci-Fi', 'Drama', 'Thriller', 'Comedy', 'Crime', 'Adventure', 'Horror', 'Romance', 'Documentary'];

const EMPTY_FORM = {
  publicId: '',
  tmdbId: '',
  title: '',
  originalTitle: '',
  synopsis: '',
  releaseYear: new Date().getFullYear(),
  releaseDate: '',
  runtimeMinutes: 120,
  genresText: '',
  language: 'English',
  ageRating: 'PG-13',
  rating: 4.5,
  popularity: 50,
  posterUrl: '',
  backdropUrl: '',
  trailerUrl: '',
  director: '',
  cast: [],
  status: 'PUBLISHED',
  isFeatured: false,
  adminApproved: true,
  assetId: ''
};

function titleFromFilename(fileName = '') {
  return fileName
    .replace(/\.[^.]+$/, '')
    .replace(/[._-]+/g, ' ')
    .replace(/\b(1080p|720p|480p|2160p|4k|x264|x265|hevc|hdrip|webrip|bluray)\b/gi, '')
    .replace(/\s+/g, ' ')
    .trim();
}

export default function MovieEditorPage() {
  const { movieId } = useParams();
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const { refreshBadges, showToast } = useOutletContext();

  const isEditing = Boolean(movieId);
  const queryAssetId = searchParams.get('assetId') || '';

  const [form, setForm] = useState(EMPTY_FORM);
  const [assets, setAssets] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [showDeleteModal, setShowDeleteModal] = useState(false);

  const [showTmdbHelper, setShowTmdbHelper] = useState(false);
  const [tmdbQuery, setTmdbQuery] = useState('');
  const [tmdbResults, setTmdbResults] = useState([]);
  const [posterError, setPosterError] = useState(false);
  const [backdropError, setBackdropError] = useState(false);

  useEffect(() => {
    let cancelled = false;
    async function load() {
      setLoading(true);
      try {
        const [mvRes, astRes] = await Promise.all([adminApi.listMovies(), adminApi.listAssets()]);
        if (cancelled) return;
        const allMovies = mvRes.movies || [];
        const allAssets = astRes.assets || [];
        setAssets(allAssets);

        if (isEditing) {
          const found = allMovies.find((m) => m.publicId === movieId);
          if (!found) {
            showToast('Movie not found.', 'error');
            navigate('/movies', { replace: true });
            return;
          }
          const linkedAsset = allAssets.find((a) => a.movieId === found.publicId);
          setForm({
            publicId: found.publicId,
            tmdbId: found.tmdbId ? String(found.tmdbId) : '',
            title: found.title || '',
            originalTitle: found.originalTitle || '',
            synopsis: found.synopsis || '',
            releaseYear: found.releaseYear || 2025,
            releaseDate: found.releaseDate || '',
            runtimeMinutes: found.runtimeMinutes || 0,
            genresText: (found.genres || []).join(', '),
            language: found.language || 'English',
            ageRating: found.ageRating || 'NR',
            rating: found.rating ?? 0,
            popularity: found.popularity ?? 50,
            posterUrl: found.posterUrl || '',
            backdropUrl: found.backdropUrl || '',
            trailerUrl: found.trailerUrl || '',
            director: found.director || '',
            cast: Array.isArray(found.cast) ? found.cast : [],
            status: found.status || 'DRAFT',
            isFeatured: Boolean(found.isFeatured),
            adminApproved: Boolean(found.adminApproved ?? true),
            assetId: linkedAsset?.publicId || ''
          });
        } else if (queryAssetId) {
          const asset = allAssets.find((a) => a.publicId === queryAssetId);
          setForm({
            ...EMPTY_FORM,
            title: asset ? titleFromFilename(asset.fileName) : '',
            runtimeMinutes: asset?.durationSeconds ? Math.max(1, Math.round(asset.durationSeconds / 60)) : 120,
            assetId: asset?.publicId || queryAssetId,
            status: 'PUBLISHED'
          });
        } else {
          setForm(EMPTY_FORM);
        }
      } catch (err) {
        showToast(err.message || 'Failed to load editor data.', 'error');
      } finally {
        if (!cancelled) setLoading(false);
      }
    }
    load();
    return () => {
      cancelled = true;
    };
  }, [isEditing, movieId, queryAssetId, navigate, showToast]);

  function toggleGenreChip(genre) {
    const current = form.genresText.split(',').map((s) => s.trim()).filter(Boolean);
    const exists = current.some((g) => g.toLowerCase() === genre.toLowerCase());
    const next = exists
      ? current.filter((g) => g.toLowerCase() !== genre.toLowerCase())
      : [...current, genre];
    setForm({ ...form, genresText: next.join(', ') });
  }

  function addCastRow() {
    setForm({
      ...form,
      cast: [...form.cast, { id: `cast_${Date.now()}`, name: '', characterName: '', role: 'Actor', profileUrl: '' }]
    });
  }

  function updateCastRow(idx, key, val) {
    const next = form.cast.map((c, i) => (i === idx ? { ...c, [key]: val } : c));
    setForm({ ...form, cast: next });
  }

  function removeCastRow(idx) {
    setForm({ ...form, cast: form.cast.filter((_, i) => i !== idx) });
  }

  async function handleTmdbSearch(e) {
    e.preventDefault();
    if (!tmdbQuery.trim()) return;
    setBusy(true);
    try {
      const res = await adminApi.searchTmdb(tmdbQuery.trim());
      setTmdbResults(res.results || []);
    } catch (err) {
      showToast(`TMDB unavailable: ${err.message}. Enter details manually below.`, 'error');
    } finally {
      setBusy(false);
    }
  }

  function applyTmdbSuggestion(r) {
    setForm({
      ...form,
      tmdbId: String(r.tmdbId || ''),
      title: r.title || form.title,
      originalTitle: r.originalTitle || r.title || form.originalTitle,
      synopsis: r.overview || r.synopsis || form.synopsis,
      releaseYear: r.releaseYear || form.releaseYear,
      posterUrl: r.posterUrl || form.posterUrl,
      backdropUrl: r.backdropUrl || form.backdropUrl
    });
    setPosterError(false);
    setBackdropError(false);
    setShowTmdbHelper(false);
    showToast(`Filled metadata from TMDB "${r.title}". Review and save below.`);
  }

  async function saveMoviePayload(queueAfter = false) {
    if (!form.title.trim()) {
      showToast('Movie title is required.', 'error');
      return;
    }
    setBusy(true);
    try {
      const cleanCast = form.cast
        .filter((c) => (c.name || '').trim().length > 0)
        .map((c, i) => ({
          id: c.id || `cast_${i + 1}`,
          name: c.name.trim(),
          characterName: (c.characterName || '').trim(),
          role: (c.role || 'Actor').trim(),
          ...(c.profileUrl?.trim() ? { profileUrl: c.profileUrl.trim() } : {})
        }));

      const payload = {
        ...(form.publicId ? { publicId: form.publicId } : {}),
        ...(form.tmdbId && Number(form.tmdbId) > 0 ? { tmdbId: Number(form.tmdbId) } : {}),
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
        popularity: Number(form.popularity) || 50,
        posterUrl: form.posterUrl.trim(),
        backdropUrl: form.backdropUrl.trim(),
        trailerUrl: form.trailerUrl.trim(),
        director: form.director.trim(),
        cast: cleanCast,
        status: form.status,
        isFeatured: Boolean(form.isFeatured),
        adminApproved: Boolean(form.adminApproved),
        ...(form.assetId ? { assetId: form.assetId } : {})
      };

      const res = await adminApi.saveMovie(payload);
      const savedMovie = res.movie;
      if (queueAfter && savedMovie?.publicId && form.assetId) {
        const delRes = await adminApi.queueMovieDelivery(savedMovie.publicId);
        showToast(`Saved "${savedMovie.title}" and queued ${delRes.queued} channel deliveries.`);
      } else {
        showToast(`Saved "${savedMovie?.title || form.title}" (${form.status}).`);
      }
      refreshBadges();
      navigate('/movies');
    } catch (err) {
      showToast(err.message || 'Could not save movie.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!form.publicId) return;
    setBusy(true);
    try {
      await adminApi.deleteMovie(form.publicId);
      showToast(`Deleted "${form.title}".`);
      refreshBadges();
      navigate('/movies', { replace: true });
    } catch (err) {
      showToast(err.message || 'Delete failed.', 'error');
    } finally {
      setBusy(false);
      setShowDeleteModal(false);
    }
  }

  if (loading) {
    return <div className="card"><p className="muted-copy">Loading movie studio...</p></div>;
  }

  const currentGenres = form.genresText.split(',').map((s) => s.trim()).filter(Boolean);

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <div className="action-row">
          <button type="button" className="btn-secondary small" onClick={() => navigate('/movies')}>
            ← Back to Movies
          </button>
          <span className="pill info">Manual Mode · No IMDb Required</span>
        </div>
        <button
          type="button"
          className="btn-secondary small"
          onClick={() => setShowTmdbHelper((v) => !v)}
        >
          {showTmdbHelper ? 'Hide Optional TMDB Lookup' : 'Optional: Auto-Fill from TMDB'}
        </button>
      </div>

      {showTmdbHelper && (
        <section className="card">
          <h3>Optional TMDB Lookup</h3>
          <p className="muted-copy" style={{ marginTop: 4 }}>
            Skip this anytime — you can enter all movie details, poster, and banner images manually below.
          </p>
          <form onSubmit={handleTmdbSearch} className="inline-form" style={{ marginTop: 12 }}>
            <input
              type="text"
              value={tmdbQuery}
              onChange={(e) => setTmdbQuery(e.target.value)}
              placeholder="Search TMDB title..."
            />
            <button type="submit" className="btn-primary" disabled={busy}>
              Search
            </button>
          </form>
          {tmdbResults.length > 0 && (
            <div className="tmdb-results">
              {tmdbResults.map((r) => (
                <div key={r.tmdbId} className="tmdb-item">
                  {isSafeWebUrl(r.posterUrl) && <img src={r.posterUrl} alt={r.title} className="poster-thumb" />}
                  <div style={{ flex: 1 }}>
                    <strong>{r.title}</strong> ({r.releaseYear})
                    <p className="muted-copy">{r.overview || r.synopsis || ''}</p>
                  </div>
                  <button type="button" className="btn-primary small" onClick={() => applyTmdbSuggestion(r)}>
                    Fill Form
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      <form
        onSubmit={(e) => {
          e.preventDefault();
          saveMoviePayload(false);
        }}
        className="two-col"
      >
        <section className="card form-stack">
          <h3>Core Details &amp; Story</h3>
          <label className="field">
            <span>Movie Title *</span>
            <input
              required
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              placeholder="Enter movie title"
            />
          </label>
          <label className="field">
            <span>Original Title (optional)</span>
            <input
              value={form.originalTitle}
              onChange={(e) => setForm({ ...form, originalTitle: e.target.value })}
              placeholder="Defaults to Movie Title"
            />
          </label>
          <label className="field">
            <span>Synopsis / Description</span>
            <textarea
              rows={4}
              value={form.synopsis}
              onChange={(e) => setForm({ ...form, synopsis: e.target.value })}
              placeholder="Write storyline or summary..."
            />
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
              <span>Release Date</span>
              <input
                type="text"
                value={form.releaseDate}
                onChange={(e) => setForm({ ...form, releaseDate: e.target.value })}
                placeholder="YYYY-MM-DD"
              />
            </label>
          </div>

          <div className="grid-2">
            <label className="field">
              <span>Runtime (minutes)</span>
              <input
                type="number"
                min="0"
                value={form.runtimeMinutes}
                onChange={(e) => setForm({ ...form, runtimeMinutes: e.target.value })}
              />
            </label>
            <label className="field">
              <span>Rating (0 – 5)</span>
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

          <div className="grid-2">
            <label className="field">
              <span>Language</span>
              <input value={form.language} onChange={(e) => setForm({ ...form, language: e.target.value })} />
            </label>
            <label className="field">
              <span>Age Rating</span>
              <input value={form.ageRating} onChange={(e) => setForm({ ...form, ageRating: e.target.value })} />
            </label>
          </div>

          <label className="field">
            <span>Director</span>
            <input value={form.director} onChange={(e) => setForm({ ...form, director: e.target.value })} />
          </label>

          <label className="field">
            <span>Genres (comma separated or tap chips)</span>
            <input
              value={form.genresText}
              onChange={(e) => setForm({ ...form, genresText: e.target.value })}
              placeholder="Action, Sci-Fi, Drama"
            />
          </label>
          <div className="pill-filter-row">
            {QUICK_GENRES.map((g) => {
              const active = currentGenres.some((item) => item.toLowerCase() === g.toLowerCase());
              return (
                <button
                  key={g}
                  type="button"
                  className={`filter-chip ${active ? 'active' : ''}`}
                  onClick={() => toggleGenreChip(g)}
                >
                  {g}
                </button>
              );
            })}
          </div>
        </section>

        <section className="panel-stack">
          <div className="card form-stack">
            <h3>Artwork, Banner &amp; Telegram Video</h3>

            <label className="field">
              <span>Poster Image URL (2:3 vertical https)</span>
              <input
                type="url"
                value={form.posterUrl}
                onChange={(e) => {
                  setPosterError(false);
                  setForm({ ...form, posterUrl: e.target.value });
                }}
                placeholder="https://example.com/poster.jpg"
              />
            </label>
            <div className="artwork-preview-row">
              <div className="poster-preview-box">
                {isSafeWebUrl(form.posterUrl) && !posterError ? (
                  <img
                    src={form.posterUrl}
                    alt="Poster preview"
                    onError={() => setPosterError(true)}
                  />
                ) : (
                  <span className="muted-copy">{posterError ? 'Image failed to load' : '2:3 Poster Preview'}</span>
                )}
              </div>
              <div className="backdrop-preview-box">
                {isSafeWebUrl(form.backdropUrl) && !backdropError ? (
                  <img
                    src={form.backdropUrl}
                    alt="Banner preview"
                    onError={() => setBackdropError(true)}
                  />
                ) : (
                  <span className="muted-copy">{backdropError ? 'Banner failed to load' : '16:9 Banner Preview'}</span>
                )}
              </div>
            </div>

            <label className="field">
              <span>Banner / Backdrop Image URL (16:9 widescreen https)</span>
              <input
                type="url"
                value={form.backdropUrl}
                onChange={(e) => {
                  setBackdropError(false);
                  setForm({ ...form, backdropUrl: e.target.value });
                }}
                placeholder="https://example.com/banner.jpg"
              />
            </label>

            <label className="field">
              <span>Trailer URL (optional https)</span>
              <input
                type="url"
                value={form.trailerUrl}
                onChange={(e) => setForm({ ...form, trailerUrl: e.target.value })}
                placeholder="https://example.com/trailer.mp4"
              />
            </label>

            <label className="field">
              <span>Linked Telegram Channel Video</span>
              <select
                value={form.assetId}
                onChange={(e) => setForm({ ...form, assetId: e.target.value })}
              >
                <option value="">No channel video linked yet</option>
                {assets.map((a) => (
                  <option key={a.publicId} value={a.publicId}>
                    {a.fileName || a.publicId} (Msg #{a.sourceMessageId} · {a.qualityLabel || 'HD'})
                  </option>
                ))}
              </select>
            </label>

            <div className="grid-2">
              <label className="field">
                <span>Publish Status</span>
                <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  <option value="PUBLISHED">Published (Visible in App)</option>
                  <option value="DRAFT">Draft (Hidden)</option>
                  <option value="UNAVAILABLE">Unavailable</option>
                  <option value="ARCHIVED">Archived</option>
                </select>
              </label>
              <label className="field">
                <span>Popularity Score</span>
                <input
                  type="number"
                  min="0"
                  value={form.popularity}
                  onChange={(e) => setForm({ ...form, popularity: e.target.value })}
                />
              </label>
            </div>

            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={form.isFeatured}
                onChange={(e) => setForm({ ...form, isFeatured: e.target.checked })}
              />
              <span>Featured in Home Hero Carousel</span>
            </label>
            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={form.adminApproved}
                onChange={(e) => setForm({ ...form, adminApproved: e.target.checked })}
              />
              <span>Lock manual details (prevent TMDB overwrite)</span>
            </label>
          </div>

          <div className="card form-stack">
            <div className="topbar">
              <h3>Cast &amp; Characters ({form.cast.length})</h3>
              <button type="button" className="btn-secondary small" onClick={addCastRow}>
                + Add Cast
              </button>
            </div>
            {form.cast.length === 0 ? (
              <p className="muted-copy">No cast added yet. Optional — tap "+ Add Cast" to enter actors manually.</p>
            ) : (
              form.cast.map((member, idx) => (
                <div key={member.id || idx} className="cast-editor-row">
                  <div className="grid-2">
                    <input
                      placeholder="Actor Name *"
                      value={member.name || ''}
                      onChange={(e) => updateCastRow(idx, 'name', e.target.value)}
                    />
                    <input
                      placeholder="Character Name"
                      value={member.characterName || ''}
                      onChange={(e) => updateCastRow(idx, 'characterName', e.target.value)}
                    />
                  </div>
                  <div className="action-row" style={{ marginTop: 8 }}>
                    <input
                      style={{ flex: 1 }}
                      placeholder="Photo URL (optional https)"
                      value={member.profileUrl || ''}
                      onChange={(e) => updateCastRow(idx, 'profileUrl', e.target.value)}
                    />
                    <button type="button" className="btn-danger small" onClick={() => removeCastRow(idx)}>
                      Remove
                    </button>
                  </div>
                </div>
              ))
            )}
          </div>

          <div className="card action-row">
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving...' : isEditing ? 'Update Movie' : 'Save Movie'}
            </button>
            {form.assetId && (
              <button
                type="button"
                className="btn-secondary"
                disabled={busy}
                onClick={() => saveMoviePayload(true)}
              >
                Save &amp; Queue User Deliveries
              </button>
            )}
            {isEditing && (
              <button
                type="button"
                className="btn-danger"
                disabled={busy}
                onClick={() => setShowDeleteModal(true)}
              >
                Delete Movie
              </button>
            )}
          </div>
        </section>
      </form>

      <ConfirmModal
        open={showDeleteModal}
        title="Delete Movie?"
        message={`Permanently delete "${form.title}" from the catalogue?`}
        confirmLabel="Delete Movie"
        busy={busy}
        onConfirm={handleDelete}
        onCancel={() => setShowDeleteModal(false)}
      />
    </div>
  );
}
