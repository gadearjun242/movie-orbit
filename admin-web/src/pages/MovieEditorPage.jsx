import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useOutletContext, useParams, useSearchParams } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';
import { IconArrowLeft, IconPlus, IconSearch, IconTrash } from '../components/Icons.jsx';
import QualityManagerPanel from '../components/QualityManagerPanel.jsx';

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
  adminApproved: true
};

function titleFromFilename(fileName = '') {
  return fileName
    .replace(/\.[^.]+$/, '')
    .replace(/[._-]+/g, ' ')
    .replace(/\b(1080p|720p|480p|360p|1440p|2160p|4k|x264|x265|hevc|hdrip|webrip|bluray)\b/gi, '')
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
  const [pendingAssetIds, setPendingAssetIds] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [showDeleteModal, setShowDeleteModal] = useState(false);

  const [showTmdbHelper, setShowTmdbHelper] = useState(false);
  const [tmdbQuery, setTmdbQuery] = useState('');
  const [tmdbResults, setTmdbResults] = useState([]);
  const [posterError, setPosterError] = useState(false);
  const [backdropError, setBackdropError] = useState(false);

  const reloadAssets = useCallback(async () => {
    const astRes = await adminApi.listAssets();
    setAssets(astRes.assets || []);
    refreshBadges();
  }, [refreshBadges]);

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
            adminApproved: Boolean(found.adminApproved ?? true)
          });
          setPendingAssetIds([]);
        } else if (queryAssetId) {
          const asset = allAssets.find((a) => a.publicId === queryAssetId);
          setForm({
            ...EMPTY_FORM,
            title: asset ? titleFromFilename(asset.fileName) : '',
            runtimeMinutes: asset?.durationSeconds ? Math.max(1, Math.round(asset.durationSeconds / 60)) : 120,
            status: 'PUBLISHED'
          });
          setPendingAssetIds(asset ? [asset.publicId] : [queryAssetId]);
        } else {
          setForm(EMPTY_FORM);
          setPendingAssetIds([]);
        }
      } catch (err) {
        showToast(err.message || 'Failed to load movie studio.', 'error');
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
    setForm({ ...form, cast: form.cast.map((c, i) => (i === idx ? { ...c, [key]: val } : c)) });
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
    showToast(`Filled details from TMDB "${r.title}".`);
  }

  async function saveMoviePayload(e) {
    e.preventDefault();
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
        ...(!isEditing && pendingAssetIds.length > 0 ? { assetIds: pendingAssetIds } : {})
      };

      const res = await adminApi.saveMovie(payload);
      const savedMovie = res.movie;
      showToast(`Saved "${savedMovie?.title || form.title}" (${form.status}).`);
      refreshBadges();
      if (!isEditing && savedMovie?.publicId) {
        navigate(`/movies/${savedMovie.publicId}`, { replace: true });
      }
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
            <IconArrowLeft size={14} />
            <span>Back to Movies</span>
          </button>
          <span className={`pill ${form.status === 'PUBLISHED' ? 'success' : 'warning'}`}>
            {form.status}
          </span>
        </div>
        <button
          type="button"
          className="btn-secondary small"
          onClick={() => setShowTmdbHelper((v) => !v)}
        >
          <IconSearch size={14} />
          <span>{showTmdbHelper ? 'Hide TMDB Lookup' : 'Auto-Fill from TMDB'}</span>
        </button>
      </div>

      {showTmdbHelper && (
        <section className="card">
          <h3 className="panel-title">Optional TMDB Lookup</h3>
          <form onSubmit={handleTmdbSearch} className="inline-form" style={{ marginTop: 12 }}>
            <input
              type="text"
              value={tmdbQuery}
              onChange={(e) => setTmdbQuery(e.target.value)}
              placeholder="Search TMDB title..."
            />
            <button type="submit" className="btn-primary small" disabled={busy}>Search</button>
          </form>
          {tmdbResults.length > 0 && (
            <div className="tmdb-results">
              {tmdbResults.map((r) => (
                <div key={r.tmdbId} className="tmdb-item">
                  {isSafeWebUrl(r.posterUrl) && <img src={r.posterUrl} alt={r.title} className="poster-thumb" />}
                  <div style={{ flex: 1, minWidth: 0 }}>
                    <strong>{r.title}</strong> ({r.releaseYear})
                    <p className="muted-copy" style={{ fontSize: '0.77rem' }}>{r.overview || r.synopsis || ''}</p>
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

      <form onSubmit={saveMoviePayload} className="editor-layout">
        <div className="panel-stack">
          <section className="card form-stack">
            <h3 className="panel-title">Metadata &amp; Story</h3>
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
              <span>Synopsis</span>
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
                  value={form.releaseDate}
                  onChange={(e) => setForm({ ...form, releaseDate: e.target.value })}
                  placeholder="YYYY-MM-DD"
                />
              </label>
            </div>

            <div className="grid-3">
              <label className="field">
                <span>Runtime (min)</span>
                <input
                  type="number"
                  min="0"
                  value={form.runtimeMinutes}
                  onChange={(e) => setForm({ ...form, runtimeMinutes: e.target.value })}
                />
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
              <label className="field">
                <span>Age Rating</span>
                <input value={form.ageRating} onChange={(e) => setForm({ ...form, ageRating: e.target.value })} />
              </label>
            </div>

            <div className="grid-2">
              <label className="field">
                <span>Language</span>
                <input value={form.language} onChange={(e) => setForm({ ...form, language: e.target.value })} />
              </label>
              <label className="field">
                <span>Director</span>
                <input value={form.director} onChange={(e) => setForm({ ...form, director: e.target.value })} />
              </label>
            </div>

            <label className="field">
              <span>Genres</span>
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

          <section className="card form-stack">
            <div className="panel-heading-row">
              <h3 className="panel-title">Artwork &amp; Trailer</h3>
            </div>
            <div className="artwork-preview-row">
              <div className="poster-preview-box">
                {isSafeWebUrl(form.posterUrl) && !posterError ? (
                  <img src={form.posterUrl} alt="Poster preview" onError={() => setPosterError(true)} />
                ) : (
                  <span className="muted-copy" style={{ fontSize: '0.7rem' }}>
                    {posterError ? 'Invalid URL' : '2:3 Poster'}
                  </span>
                )}
              </div>
              <div className="backdrop-preview-box">
                {isSafeWebUrl(form.backdropUrl) && !backdropError ? (
                  <img src={form.backdropUrl} alt="Banner preview" onError={() => setBackdropError(true)} />
                ) : (
                  <span className="muted-copy" style={{ fontSize: '0.74rem' }}>
                    {backdropError ? 'Invalid Banner URL' : '16:9 Widescreen Banner'}
                  </span>
                )}
              </div>
            </div>
            <label className="field">
              <span>Poster Image URL (2:3 vertical)</span>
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
            <label className="field">
              <span>Banner / Backdrop URL (16:9)</span>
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
              <span>Trailer URL (optional)</span>
              <input
                type="url"
                value={form.trailerUrl}
                onChange={(e) => setForm({ ...form, trailerUrl: e.target.value })}
                placeholder="https://example.com/trailer.mp4"
              />
            </label>
          </section>

          <section className="card form-stack">
            <div className="panel-heading-row">
              <h3 className="panel-title">Cast &amp; Crew ({form.cast.length})</h3>
              <button type="button" className="btn-secondary xsmall" onClick={addCastRow}>
                <IconPlus size={13} />
                <span>Add Cast</span>
              </button>
            </div>
            {form.cast.length === 0 ? (
              <p className="muted-copy">No cast added yet (optional).</p>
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
                      placeholder="Photo URL (optional)"
                      value={member.profileUrl || ''}
                      onChange={(e) => updateCastRow(idx, 'profileUrl', e.target.value)}
                    />
                    <button type="button" className="btn-icon-sm danger" onClick={() => removeCastRow(idx)} aria-label="Remove cast">
                      <IconTrash size={14} />
                    </button>
                  </div>
                </div>
              ))
            )}
          </section>
        </div>

        <div className="panel-stack">
          <QualityManagerPanel
            movieId={isEditing ? form.publicId : ''}
            allAssets={assets}
            pendingAssetIds={pendingAssetIds}
            onPendingChange={setPendingAssetIds}
            onAssetsReload={reloadAssets}
            showToast={showToast}
          />

          <section className="card form-stack">
            <h3 className="panel-title">Publishing Controls</h3>
            <div className="grid-2">
              <label className="field">
                <span>Status</span>
                <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  <option value="PUBLISHED">Published (Live in App)</option>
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
              <span>Feature in Home Hero Carousel</span>
            </label>
            <label className="checkbox-field">
              <input
                type="checkbox"
                checked={form.adminApproved}
                onChange={(e) => setForm({ ...form, adminApproved: e.target.checked })}
              />
              <span>Lock manual details against TMDB overwrite</span>
            </label>

            <div className="action-row" style={{ marginTop: 6, justifyContent: 'space-between' }}>
              <button type="submit" className="btn-primary" disabled={busy}>
                {busy ? 'Saving...' : isEditing ? 'Save Changes' : 'Create Movie'}
              </button>
              {isEditing && (
                <button
                  type="button"
                  className="btn-danger"
                  disabled={busy}
                  onClick={() => setShowDeleteModal(true)}
                >
                  <IconTrash size={14} />
                  <span>Delete</span>
                </button>
              )}
            </div>
          </section>
        </div>
      </form>

      <ConfirmModal
        open={showDeleteModal}
        title="Delete Movie?"
        message={`Permanently delete "${form.title}" from the catalogue? Linked video assets will become unmatched.`}
        confirmLabel="Delete Movie"
        busy={busy}
        onConfirm={handleDelete}
        onCancel={() => setShowDeleteModal(false)}
      />
    </div>
  );
}
