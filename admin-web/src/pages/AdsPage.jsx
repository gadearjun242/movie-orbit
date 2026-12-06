import React, { useCallback, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

function makeDefaultForm() {
  const nowIso = new Date().toISOString().slice(0, 16);
  const nextMonthIso = new Date(Date.now() + 30 * 86400 * 1000).toISOString().slice(0, 16);
  return {
    publicId: '',
    title: '',
    advertiserName: '',
    placement: 'BANNER_HOME',
    mediaType: 'IMAGE',
    mediaUrl: '',
    clickThroughUrl: '',
    durationSeconds: 15,
    skipAfterSeconds: 5,
    priority: 10,
    status: 'ACTIVE',
    startAt: nowIso,
    endAt: nextMonthIso
  };
}

export default function AdsPage() {
  const { refreshBadges, showToast } = useOutletContext();

  const [campaigns, setCampaigns] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [form, setForm] = useState(() => makeDefaultForm());
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [previewError, setPreviewError] = useState(false);

  const loadAds = useCallback(async () => {
    setLoading(true);
    try {
      const res = await adminApi.listAds();
      setCampaigns(res.campaigns || []);
      refreshBadges();
    } catch (err) {
      showToast(err.message || 'Failed to load ad campaigns.', 'error');
    } finally {
      setLoading(false);
    }
  }, [refreshBadges, showToast]);

  useEffect(() => {
    loadAds();
  }, [loadAds]);

  function startEdit(c) {
    setPreviewError(false);
    setForm({
      publicId: c.publicId || '',
      title: c.title || '',
      advertiserName: c.advertiserName || '',
      placement: c.placement || 'BANNER_HOME',
      mediaType: c.mediaType || 'IMAGE',
      mediaUrl: c.mediaUrl || '',
      clickThroughUrl: c.clickThroughUrl || '',
      durationSeconds: c.durationSeconds ?? 15,
      skipAfterSeconds: c.skipAfterSeconds ?? 5,
      priority: c.priority ?? 10,
      status: c.status || 'ACTIVE',
      startAt: c.startAt ? new Date(c.startAt).toISOString().slice(0, 16) : makeDefaultForm().startAt,
      endAt: c.endAt ? new Date(c.endAt).toISOString().slice(0, 16) : makeDefaultForm().endAt
    });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  async function handleSaveAd(e) {
    e.preventDefault();
    if (!isSafeWebUrl(form.mediaUrl)) {
      showToast('Creative Media URL must be a valid http or https URL.', 'error');
      return;
    }
    if (form.clickThroughUrl && !isSafeWebUrl(form.clickThroughUrl)) {
      showToast('Click-Through URL must be a valid http or https URL.', 'error');
      return;
    }
    setBusy(true);
    try {
      await adminApi.saveAd({
        ...(form.publicId ? { publicId: form.publicId } : {}),
        title: form.title.trim(),
        advertiserName: form.advertiserName.trim(),
        placement: form.placement,
        mediaType: form.mediaType,
        mediaUrl: form.mediaUrl.trim(),
        clickThroughUrl: form.clickThroughUrl.trim() || undefined,
        durationSeconds: Number(form.durationSeconds) || 15,
        skipAfterSeconds: Number(form.skipAfterSeconds) || 5,
        priority: Number(form.priority) || 10,
        status: form.status,
        startAt: new Date(form.startAt).toISOString(),
        endAt: new Date(form.endAt).toISOString()
      });
      showToast(form.publicId ? `Updated "${form.title}".` : `Created ad campaign "${form.title}".`);
      setForm(makeDefaultForm());
      setPreviewError(false);
      await loadAds();
    } catch (err) {
      showToast(err.message || 'Could not save ad campaign.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleToggleStatus(c) {
    const nextStatus = c.status === 'ACTIVE' ? 'PAUSED' : 'ACTIVE';
    setBusy(true);
    try {
      await adminApi.saveAd({
        publicId: c.publicId,
        title: c.title,
        advertiserName: c.advertiserName,
        placement: c.placement,
        mediaType: c.mediaType,
        mediaUrl: c.mediaUrl,
        clickThroughUrl: c.clickThroughUrl || undefined,
        durationSeconds: Number(c.durationSeconds) || 15,
        skipAfterSeconds: Number(c.skipAfterSeconds) || 5,
        priority: Number(c.priority) || 10,
        status: nextStatus,
        startAt: new Date(c.startAt).toISOString(),
        endAt: new Date(c.endAt).toISOString()
      });
      showToast(`Campaign "${c.title}" is now ${nextStatus}.`);
      await loadAds();
    } catch (err) {
      showToast(err.message || 'Could not update campaign status.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleDelete() {
    if (!deleteTarget) return;
    setBusy(true);
    try {
      await adminApi.deleteAd(deleteTarget.publicId);
      showToast(`Deleted campaign "${deleteTarget.title}".`);
      if (form.publicId === deleteTarget.publicId) {
        setForm(makeDefaultForm());
      }
      setDeleteTarget(null);
      await loadAds();
    } catch (err) {
      showToast(err.message || 'Could not delete campaign.', 'error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="panel-stack">
      <div className="two-col">
        <section className="card">
          <div className="topbar">
            <h3>{form.publicId ? 'Edit Ad Campaign' : 'Create Ad Campaign'}</h3>
            {form.publicId && (
              <button
                type="button"
                className="btn-secondary small"
                onClick={() => {
                  setForm(makeDefaultForm());
                  setPreviewError(false);
                }}
              >
                New Campaign
              </button>
            )}
          </div>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Playback caps: Pre-roll once, first mid-roll at 10:00 (12:00 min spacing, max 3/session).
          </p>

          <form onSubmit={handleSaveAd} className="form-stack" style={{ marginTop: 14 }}>
            <label className="field">
              <span>Campaign Title *</span>
              <input
                required
                value={form.title}
                onChange={(e) => setForm({ ...form, title: e.target.value })}
                placeholder="Summer Launch Banner"
              />
            </label>
            <label className="field">
              <span>Advertiser Name *</span>
              <input
                required
                value={form.advertiserName}
                onChange={(e) => setForm({ ...form, advertiserName: e.target.value })}
                placeholder="Acme Studios"
              />
            </label>

            <div className="grid-2">
              <label className="field">
                <span>Placement</span>
                <select value={form.placement} onChange={(e) => setForm({ ...form, placement: e.target.value })}>
                  <option value="BANNER_HOME">Banner — Home</option>
                  <option value="BANNER_DETAILS">Banner — Details</option>
                  <option value="VIDEO_PREROLL">Video — Pre-roll</option>
                  <option value="VIDEO_MIDROLL">Video — Mid-roll</option>
                </select>
              </label>
              <label className="field">
                <span>Media Type</span>
                <select
                  value={form.mediaType}
                  onChange={(e) => {
                    setPreviewError(false);
                    setForm({ ...form, mediaType: e.target.value });
                  }}
                >
                  <option value="IMAGE">Image</option>
                  <option value="VIDEO">MP4 Video</option>
                </select>
              </label>
            </div>

            <label className="field">
              <span>Creative Media URL (https) *</span>
              <input
                type="url"
                required
                value={form.mediaUrl}
                onChange={(e) => {
                  setPreviewError(false);
                  setForm({ ...form, mediaUrl: e.target.value });
                }}
                placeholder="https://cdn.example.com/ad-creative.jpg"
              />
            </label>

            {isSafeWebUrl(form.mediaUrl) && (
              <div className="backdrop-preview-box" style={{ width: '100%', maxHeight: 170 }}>
                {form.mediaType === 'IMAGE' && !previewError ? (
                  <img
                    src={form.mediaUrl}
                    alt="Ad creative preview"
                    onError={() => setPreviewError(true)}
                  />
                ) : form.mediaType === 'VIDEO' && !previewError ? (
                  <video
                    src={form.mediaUrl}
                    controls
                    muted
                    style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                    onError={() => setPreviewError(true)}
                  />
                ) : (
                  <span className="muted-copy">Creative preview unavailable</span>
                )}
              </div>
            )}

            <label className="field">
              <span>Click-Through URL (optional https)</span>
              <input
                type="url"
                value={form.clickThroughUrl}
                onChange={(e) => setForm({ ...form, clickThroughUrl: e.target.value })}
                placeholder="https://advertiser.example.com"
              />
            </label>

            <div className="grid-2">
              <label className="field">
                <span>Duration (sec)</span>
                <input
                  type="number"
                  min="1"
                  max="120"
                  value={form.durationSeconds}
                  onChange={(e) => setForm({ ...form, durationSeconds: e.target.value })}
                />
              </label>
              <label className="field">
                <span>Skip After (sec)</span>
                <input
                  type="number"
                  min="0"
                  max="60"
                  value={form.skipAfterSeconds}
                  onChange={(e) => setForm({ ...form, skipAfterSeconds: e.target.value })}
                />
              </label>
            </div>

            <div className="grid-2">
              <label className="field">
                <span>Status</span>
                <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })}>
                  <option value="ACTIVE">ACTIVE</option>
                  <option value="PAUSED">PAUSED</option>
                  <option value="DRAFT">DRAFT</option>
                  <option value="ENDED">ENDED</option>
                </select>
              </label>
              <label className="field">
                <span>Priority (1–100)</span>
                <input
                  type="number"
                  min="1"
                  max="100"
                  value={form.priority}
                  onChange={(e) => setForm({ ...form, priority: e.target.value })}
                />
              </label>
            </div>

            <div className="grid-2">
              <label className="field">
                <span>Start Window</span>
                <input
                  type="datetime-local"
                  required
                  value={form.startAt}
                  onChange={(e) => setForm({ ...form, startAt: e.target.value })}
                />
              </label>
              <label className="field">
                <span>End Window</span>
                <input
                  type="datetime-local"
                  required
                  value={form.endAt}
                  onChange={(e) => setForm({ ...form, endAt: e.target.value })}
                />
              </label>
            </div>

            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Saving...' : form.publicId ? 'Update Campaign' : 'Save Campaign'}
            </button>
          </form>
        </section>

        <section className="panel-stack">
          <div className="card topbar">
            <h3>Campaigns ({campaigns.length})</h3>
            <button type="button" className="btn-secondary small" onClick={loadAds} disabled={loading}>
              Refresh
            </button>
          </div>

          {loading ? (
            <div className="card"><p className="muted-copy">Loading ad campaigns...</p></div>
          ) : campaigns.length === 0 ? (
            <div className="card">
              <p className="muted-copy">
                Zero campaigns configured. Android playback runs cleanly with zero ads.
              </p>
            </div>
          ) : (
            campaigns.map((c) => (
              <article key={c.publicId} className="card">
                <div className="topbar">
                  <div>
                    <strong>{c.title}</strong>
                    <div className="muted-copy">
                      {c.advertiserName} · <code>{c.placement}</code> · {c.mediaType}
                    </div>
                  </div>
                  <span className={`pill ${c.status === 'ACTIVE' ? 'success' : 'warning'}`}>
                    {c.status}
                  </span>
                </div>
                <p className="muted-copy" style={{ marginTop: 8 }}>
                  Window: {new Date(c.startAt).toLocaleDateString()} – {new Date(c.endAt).toLocaleDateString()}
                </p>
                <div className="action-row" style={{ marginTop: 12 }}>
                  <button type="button" className="btn-primary small" onClick={() => startEdit(c)} disabled={busy}>
                    Edit
                  </button>
                  <button
                    type="button"
                    className="btn-secondary small"
                    onClick={() => handleToggleStatus(c)}
                    disabled={busy}
                  >
                    {c.status === 'ACTIVE' ? 'Pause' : 'Activate'}
                  </button>
                  <button
                    type="button"
                    className="btn-danger small"
                    onClick={() => setDeleteTarget(c)}
                    disabled={busy}
                  >
                    Delete
                  </button>
                </div>
              </article>
            ))
          )}
        </section>
      </div>

      <ConfirmModal
        open={Boolean(deleteTarget)}
        title="Delete Ad Campaign?"
        message={`Delete "${deleteTarget?.title}"? Active placements for this campaign will stop immediately.`}
        confirmLabel="Delete Campaign"
        busy={busy}
        onConfirm={handleDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
