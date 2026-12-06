import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

const ASSET_FILTERS = ['ALL', 'UNMATCHED', 'SUGGESTED', 'LINKED'];

export default function IngestionPage() {
  const navigate = useNavigate();
  const { refreshBadges, showToast } = useOutletContext();

  const [assets, setAssets] = useState([]);
  const [movies, setMovies] = useState([]);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [linkTarget, setLinkTarget] = useState({});
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [showRegister, setShowRegister] = useState(false);

  const [regForm, setRegForm] = useState({
    sourceMessageId: '',
    sourceChatId: '',
    fileName: '',
    qualityLabel: '1080p',
    durationSeconds: '',
    fileSizeMb: '',
    fileId: ''
  });

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [asRes, mvRes] = await Promise.all([adminApi.listAssets(), adminApi.listMovies()]);
      setAssets(asRes.assets || []);
      setMovies(mvRes.movies || []);
      refreshBadges();
    } catch (err) {
      showToast(err.message || 'Failed to load Telegram channel assets.', 'error');
    } finally {
      setLoading(false);
    }
  }, [refreshBadges, showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filteredAssets = useMemo(() => {
    return assets.filter((a) => statusFilter === 'ALL' || a.matchStatus === statusFilter);
  }, [assets, statusFilter]);

  async function handleSyncTelegram() {
    setSyncing(true);
    try {
      const res = await adminApi.syncAssets();
      if (res.webhookActive) {
        showToast(res.message || 'Telegram webhook is active; use Register Channel Video for older posts.');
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
    setSyncing(true);
    try {
      const msgId = Number.parseInt(regForm.sourceMessageId, 10);
      if (Number.isNaN(msgId) || msgId < 1) {
        showToast('Enter a valid Telegram channel message number.', 'error');
        setSyncing(false);
        return;
      }
      const mb = Number(regForm.fileSizeMb || 0);
      const res = await adminApi.registerAsset({
        sourceMessageId: msgId,
        ...(regForm.sourceChatId.trim() ? { sourceChatId: regForm.sourceChatId.trim() } : {}),
        fileName: regForm.fileName.trim(),
        qualityLabel: regForm.qualityLabel.trim() || 'HD',
        durationSeconds: Number.parseInt(regForm.durationSeconds || '0', 10) || 0,
        fileSizeBytes: mb > 0 ? Math.round(mb * 1024 * 1024) : 0,
        ...(regForm.fileId.trim() ? { fileId: regForm.fileId.trim() } : {})
      });
      setRegForm({
        sourceMessageId: '',
        sourceChatId: '',
        fileName: '',
        qualityLabel: '1080p',
        durationSeconds: '',
        fileSizeMb: '',
        fileId: ''
      });
      setShowRegister(false);
      showToast(`Registered "${res.asset?.fileName}". You can now publish it directly as a movie!`);
      await loadData();
    } catch (err) {
      showToast(err.message || 'Could not register channel video.', 'error');
    } finally {
      setSyncing(false);
    }
  }

  async function handleLinkAsset(asset) {
    const selectedMovieId = linkTarget[asset.publicId];
    const movie = movies.find((m) => m.publicId === selectedMovieId);
    if (!movie) {
      showToast('Select an existing movie first, or tap "Publish as Movie" to create one.', 'error');
      return;
    }
    try {
      await adminApi.saveMovie({
        publicId: movie.publicId,
        title: movie.title,
        assetId: asset.publicId
      });
      showToast(`Linked ${asset.fileName} to ${movie.title}.`);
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
        <div>
          <h3>Telegram Source Channel Videos ({assets.length})</h3>
          <p className="muted-copy" style={{ marginTop: 4 }}>
            Sync channel posts or register a video manually, then publish directly with custom artwork—no IMDb needed.
          </p>
        </div>
        <div className="action-row">
          <button type="button" className="btn-primary" onClick={() => setShowRegister((v) => !v)}>
            {showRegister ? 'Close Form' : '+ Register Channel Video'}
          </button>
          <button type="button" className="btn-secondary" onClick={handleSyncTelegram} disabled={syncing}>
            {syncing ? 'Syncing...' : 'Sync Telegram Posts'}
          </button>
        </div>
      </div>

      {showRegister && (
        <section className="card">
          <h3>Register Telegram Source Channel Video</h3>
          <p className="muted-copy" style={{ marginTop: 4 }}>
            Enter the message ID and filename from your private MovieOrbit source channel.
          </p>
          <form onSubmit={handleRegisterVideo} className="form-stack" style={{ marginTop: 14 }}>
            <div className="grid-2">
              <label className="field">
                <span>Video File / Display Name *</span>
                <input
                  required
                  value={regForm.fileName}
                  onChange={(e) => setRegForm({ ...regForm, fileName: e.target.value })}
                  placeholder="Solaris_Drift_2025_1080p.mp4"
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
            <div className="grid-2">
              <label className="field">
                <span>Quality Label</span>
                <input
                  value={regForm.qualityLabel}
                  onChange={(e) => setRegForm({ ...regForm, qualityLabel: e.target.value })}
                  placeholder="1080p / HD / 4K"
                />
              </label>
              <label className="field">
                <span>File Size (MB, optional)</span>
                <input
                  type="number"
                  min="0"
                  value={regForm.fileSizeMb}
                  onChange={(e) => setRegForm({ ...regForm, fileSizeMb: e.target.value })}
                  placeholder="1450"
                />
              </label>
            </div>
            <div className="grid-2">
              <label className="field">
                <span>Duration (seconds, optional)</span>
                <input
                  type="number"
                  min="0"
                  value={regForm.durationSeconds}
                  onChange={(e) => setRegForm({ ...regForm, durationSeconds: e.target.value })}
                  placeholder="7200"
                />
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
            <label className="field">
              <span>Telegram File ID (optional)</span>
              <input
                value={regForm.fileId}
                onChange={(e) => setRegForm({ ...regForm, fileId: e.target.value })}
                placeholder="Optional Bot API file_id"
              />
            </label>
            <div className="action-row">
              <button type="submit" className="btn-primary" disabled={syncing}>
                Save Channel Video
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
        <div className="card"><p className="muted-copy">Loading Telegram assets...</p></div>
      ) : filteredAssets.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 28 }}>
          <p className="muted-copy">
            No Telegram channel videos match this filter. Tap "+ Register Channel Video" or "Sync Telegram Posts".
          </p>
        </div>
      ) : (
        <div className="panel-stack">
          {filteredAssets.map((a) => {
            const linkedMovie = movies.find((m) => m.publicId === a.movieId);
            return (
              <article key={a.publicId} className="card">
                <div className="topbar">
                  <div>
                    <strong>{a.fileName || a.publicId}</strong>
                    <div className="muted-copy">
                      Msg #{a.sourceMessageId} · {Math.round((a.fileSizeBytes || 0) / (1024 * 1024))} MB · {a.qualityLabel || 'HD'} · {a.mimeType}
                    </div>
                  </div>
                  <span className={`pill ${a.matchStatus === 'LINKED' ? 'success' : 'warning'}`}>
                    {a.matchStatus}
                  </span>
                </div>

                {linkedMovie && (
                  <p className="muted-copy" style={{ marginTop: 8 }}>
                    Linked Movie: <strong>{linkedMovie.title}</strong> ({linkedMovie.status})
                  </p>
                )}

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
                    {linkedMovie ? 'Edit Linked Movie' : 'Publish as Movie (Manual)'}
                  </button>

                  <select
                    className="inline-select"
                    value={linkTarget[a.publicId] ?? a.movieId ?? ''}
                    onChange={(e) => setLinkTarget({ ...linkTarget, [a.publicId]: e.target.value })}
                  >
                    <option value="">Link to existing movie...</option>
                    {movies.map((m) => (
                      <option key={m.publicId} value={m.publicId}>
                        {m.title} ({m.releaseYear})
                      </option>
                    ))}
                  </select>
                  <button type="button" className="btn-secondary small" onClick={() => handleLinkAsset(a)}>
                    Link
                  </button>
                  <button type="button" className="btn-danger small" onClick={() => setDeleteTarget(a)}>
                    Delete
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
        message={`Remove "${deleteTarget?.fileName || deleteTarget?.publicId}" from the ingestion queue?`}
        confirmLabel="Remove Asset"
        onConfirm={handleDeleteAsset}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
