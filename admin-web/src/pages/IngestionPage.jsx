import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';
import EmptyState from '../components/EmptyState.jsx';
import { IconLink, IconPlus, IconRefresh, IconSearch, IconTelegram, IconTrash } from '../components/Icons.jsx';
import QualityBadge, {
  QUALITY_PRESETS,
  formatBytes,
  formatDuration,
  inferQualityFromName,
  normalizeQuality
} from '../components/QualityBadge.jsx';

const ASSET_FILTERS = ['ALL', 'UNMATCHED', 'SUGGESTED', 'LINKED'];

export default function IngestionPage() {
  const navigate = useNavigate();
  const { refreshBadges, showToast } = useOutletContext();

  const [assets, setAssets] = useState([]);
  const [movies, setMovies] = useState([]);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [query, setQuery] = useState('');
  const [linkTarget, setLinkTarget] = useState({});
  const [qualityTarget, setQualityTarget] = useState({});
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [showRegister, setShowRegister] = useState(false);

  const [regForm, setRegForm] = useState({
    sourceMessageId: '',
    sourceChatId: '',
    fileName: '',
    qualityLabel: '1080p',
    durationSeconds: '',
    fileSizeMb: '',
    codec: 'H.264',
    movieId: ''
  });

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [asRes, mvRes] = await Promise.all([adminApi.listAssets(), adminApi.listMovies()]);
      setAssets(asRes.assets || []);
      setMovies(mvRes.movies || []);
      refreshBadges();
    } catch (err) {
      showToast(err.message || 'Failed to load Telegram videos.', 'error');
    } finally {
      setLoading(false);
    }
  }, [refreshBadges, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filteredAssets = useMemo(() => {
    const q = query.trim().toLowerCase();
    return assets.filter((a) => {
      if (statusFilter !== 'ALL' && a.matchStatus !== statusFilter) return false;
      if (!q) return true;
      return (
        (a.fileName || '').toLowerCase().includes(q) ||
        String(a.sourceMessageId || '').includes(q) ||
        normalizeQuality(a.qualityLabel).toLowerCase().includes(q)
      );
    });
  }, [assets, statusFilter, query]);

  async function handleSyncTelegram() {
    setSyncing(true);
    try {
      const res = await adminApi.syncAssets();
      if (res.webhookActive) {
        showToast(res.message || 'Webhook active; register older posts manually.');
      } else {
        showToast(`Synced ${res.synced ?? 0} video post(s) from Telegram.`);
        await loadData();
      }
    } catch (err) {
      showToast(err.message || 'Could not sync Telegram posts.', 'error');
    } finally {
      setSyncing(false);
    }
  }

  async function handleRegisterVideo(e) {
    e.preventDefault();
    const msgId = Number.parseInt(regForm.sourceMessageId, 10);
    if (Number.isNaN(msgId) || msgId < 1) {
      showToast('Enter a valid Telegram message ID.', 'error');
      return;
    }
    setSyncing(true);
    try {
      const mb = Number(regForm.fileSizeMb || 0);
      await adminApi.registerAsset({
        sourceMessageId: msgId,
        ...(regForm.sourceChatId.trim() ? { sourceChatId: regForm.sourceChatId.trim() } : {}),
        fileName: regForm.fileName.trim(),
        qualityLabel: regForm.qualityLabel,
        codec: regForm.codec.trim(),
        durationSeconds: Number.parseInt(regForm.durationSeconds || '0', 10) || 0,
        fileSizeBytes: mb > 0 ? Math.round(mb * 1024 * 1024) : 0,
        ...(regForm.movieId ? { movieId: regForm.movieId } : {})
      });
      setRegForm({
        sourceMessageId: '',
        sourceChatId: '',
        fileName: '',
        qualityLabel: '1080p',
        durationSeconds: '',
        fileSizeMb: '',
        codec: 'H.264',
        movieId: ''
      });
      setShowRegister(false);
      showToast(`Registered ${regForm.qualityLabel} video successfully.`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Could not register channel video.', 'error');
    } finally {
      setSyncing(false);
    }
  }

  async function handleLinkAsset(asset) {
    const selectedMovieId = linkTarget[asset.publicId] ?? asset.movieId;
    const movie = movies.find((m) => m.publicId === selectedMovieId);
    if (!movie) {
      showToast('Pick a target movie first, or create a new movie from this video.', 'error');
      return;
    }
    const qLabel = qualityTarget[asset.publicId] || normalizeQuality(asset.qualityLabel || inferQualityFromName(asset.fileName));
    try {
      await adminApi.linkMovieAsset(movie.publicId, {
        assetId: asset.publicId,
        qualityLabel: qLabel
      });
      showToast(`Attached ${qLabel} stream to "${movie.title}".`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Link failed.', 'error');
    }
  }

  async function handleDeleteAsset() {
    if (!deleteTarget) return;
    try {
      await adminApi.deleteAsset(deleteTarget.publicId);
      showToast(`Removed "${deleteTarget.fileName || deleteTarget.publicId}".`);
      setDeleteTarget(null);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Delete failed.', 'error');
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
            placeholder="Filter by filename, quality, or message #..."
          />
        </div>
        <div className="action-row">
          <button type="button" className="btn-secondary small" onClick={handleSyncTelegram} disabled={syncing}>
            <IconRefresh size={14} />
            <span>{syncing ? 'Syncing...' : 'Sync Posts'}</span>
          </button>
          <button type="button" className="btn-primary small" onClick={() => setShowRegister((v) => !v)}>
            <IconPlus size={14} />
            <span>{showRegister ? 'Close Form' : 'Register Video'}</span>
          </button>
        </div>
      </div>

      {showRegister && (
        <section className="card">
          <h3 className="panel-title">Register Telegram Source Channel Video</h3>
          <p className="muted-copy" style={{ marginTop: 4 }}>
            Register one or multiple quality files (480p, 720p, 1080p, 4K) and attach them to the same movie.
          </p>
          <form onSubmit={handleRegisterVideo} className="form-stack" style={{ marginTop: 14 }}>
            <div className="quality-preset-row">
              {QUALITY_PRESETS.map((p) => (
                <button
                  key={p}
                  type="button"
                  className={`filter-chip ${regForm.qualityLabel === p ? 'active' : ''}`}
                  onClick={() => setRegForm((prev) => ({ ...prev, qualityLabel: p }))}
                >
                  {p}
                </button>
              ))}
            </div>
            <div className="grid-2">
              <label className="field">
                <span>File Name *</span>
                <input
                  required
                  value={regForm.fileName}
                  onChange={(e) => {
                    const val = e.target.value;
                    setRegForm((prev) => ({
                      ...prev,
                      fileName: val,
                      qualityLabel: /(2160p|4k|1440p|1080p|720p|480p|360p)/i.test(val)
                        ? inferQualityFromName(val)
                        : prev.qualityLabel
                    }));
                  }}
                  placeholder="Movie_2026_1080p.mp4"
                />
              </label>
              <label className="field">
                <span>Channel Message ID *</span>
                <input
                  type="number"
                  min="1"
                  required
                  value={regForm.sourceMessageId}
                  onChange={(e) => setRegForm({ ...regForm, sourceMessageId: e.target.value })}
                  placeholder="e.g. 42"
                />
              </label>
            </div>
            <div className="grid-3">
              <label className="field">
                <span>File Size (MB)</span>
                <input
                  type="number"
                  min="0"
                  value={regForm.fileSizeMb}
                  onChange={(e) => setRegForm({ ...regForm, fileSizeMb: e.target.value })}
                  placeholder="1450"
                />
              </label>
              <label className="field">
                <span>Duration (sec)</span>
                <input
                  type="number"
                  min="0"
                  value={regForm.durationSeconds}
                  onChange={(e) => setRegForm({ ...regForm, durationSeconds: e.target.value })}
                  placeholder="7200"
                />
              </label>
              <label className="field">
                <span>Codec</span>
                <input
                  value={regForm.codec}
                  onChange={(e) => setRegForm({ ...regForm, codec: e.target.value })}
                  placeholder="H.264 / HEVC"
                />
              </label>
            </div>
            <div className="grid-2">
              <label className="field">
                <span>Attach Directly to Movie (optional)</span>
                <select value={regForm.movieId} onChange={(e) => setRegForm({ ...regForm, movieId: e.target.value })}>
                  <option value="">Leave unmatched for now</option>
                  {movies.map((m) => (
                    <option key={m.publicId} value={m.publicId}>
                      {m.title} ({m.releaseYear})
                    </option>
                  ))}
                </select>
              </label>
              <label className="field">
                <span>Source Chat ID (blank = server default)</span>
                <input
                  value={regForm.sourceChatId}
                  onChange={(e) => setRegForm({ ...regForm, sourceChatId: e.target.value })}
                  placeholder="-100..."
                />
              </label>
            </div>
            <div className="action-row" style={{ justifyContent: 'flex-end' }}>
              <button type="submit" className="btn-primary small" disabled={syncing}>
                Save {regForm.qualityLabel} Video
              </button>
            </div>
          </form>
        </section>
      )}

      <div className="pill-filter-row">
        {ASSET_FILTERS.map((f) => (
          <button
            key={f}
            type="button"
            className={`filter-chip ${statusFilter === f ? 'active' : ''}`}
            onClick={() => setStatusFilter(f)}
          >
            {f}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="card"><p className="muted-copy">Loading Telegram channel videos...</p></div>
      ) : filteredAssets.length === 0 ? (
        <EmptyState
          icon={IconTelegram}
          title="No videos match this filter"
          description="Sync new channel posts or register a Telegram video message manually."
          actions={
            <button type="button" className="btn-primary small" onClick={() => setShowRegister(true)}>
              <IconPlus size={14} />
              <span>Register Video</span>
            </button>
          }
        />
      ) : (
        <div className="panel-stack">
          {filteredAssets.map((a) => {
            const linkedMovie = movies.find((m) => m.publicId === a.movieId);
            const currentQuality =
              qualityTarget[a.publicId] || normalizeQuality(a.qualityLabel || inferQualityFromName(a.fileName));
            return (
              <article key={a.publicId} className="card">
                <div className="panel-heading-row">
                  <div style={{ minWidth: 0, flex: 1 }}>
                    <div className="quality-row-badges" style={{ marginBottom: 5 }}>
                      <QualityBadge label={a.qualityLabel} isDefault={a.isDefault} />
                      <span className="mono-chip">Msg #{a.sourceMessageId}</span>
                      <span className="mono-chip subtle">{formatBytes(a.fileSizeBytes)}</span>
                      {a.durationSeconds > 0 && (
                        <span className="mono-chip subtle">{formatDuration(a.durationSeconds)}</span>
                      )}
                    </div>
                    <strong style={{ fontSize: '0.92rem', wordBreak: 'break-word' }}>
                      {a.fileName || a.publicId}
                    </strong>
                    {linkedMovie && (
                      <div className="muted-copy" style={{ marginTop: 4, fontSize: '0.78rem' }}>
                        Attached to <strong style={{ color: 'var(--text)' }}>{linkedMovie.title}</strong> ({linkedMovie.status})
                      </div>
                    )}
                  </div>
                  <span className={`pill ${a.matchStatus === 'LINKED' ? 'success' : 'warning'}`}>
                    {a.matchStatus}
                  </span>
                </div>

                <div className="action-row" style={{ marginTop: 14 }}>
                  <button
                    type="button"
                    className="btn-primary small"
                    onClick={() =>
                      linkedMovie
                        ? navigate(`/movies/${linkedMovie.publicId}`)
                        : navigate(`/movies/new?assetId=${encodeURIComponent(a.publicId)}`)
                    }
                  >
                    {linkedMovie ? 'Open Movie Studio' : 'Create Movie'}
                  </button>

                  <select
                    className="inline-select"
                    value={linkTarget[a.publicId] ?? a.movieId ?? ''}
                    onChange={(e) => setLinkTarget({ ...linkTarget, [a.publicId]: e.target.value })}
                  >
                    <option value="">Attach to movie...</option>
                    {movies.map((m) => (
                      <option key={m.publicId} value={m.publicId}>
                        {m.title} ({m.releaseYear})
                      </option>
                    ))}
                  </select>
                  <select
                    className="inline-select"
                    style={{ minWidth: 96 }}
                    value={currentQuality}
                    onChange={(e) => setQualityTarget({ ...qualityTarget, [a.publicId]: e.target.value })}
                  >
                    {QUALITY_PRESETS.map((p) => (
                      <option key={p} value={p}>{p}</option>
                    ))}
                  </select>
                  <button type="button" className="btn-secondary small" onClick={() => handleLinkAsset(a)}>
                    <IconLink size={13} />
                    <span>Attach</span>
                  </button>
                  <button
                    type="button"
                    className="btn-icon-sm danger"
                    onClick={() => setDeleteTarget(a)}
                    aria-label="Delete asset"
                  >
                    <IconTrash size={14} />
                  </button>
                </div>
              </article>
            );
          })}
        </div>
      )}

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Channel Video?"
        message={`Remove "${deleteTarget?.fileName || deleteTarget?.publicId}" permanently?`}
        confirmLabel="Remove Asset"
        onConfirm={handleDeleteAsset}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
