import React, { useState } from 'react';
import { adminApi } from '../api/client.js';

export default function AdsAndNotificationsPanel({ ads, movies, mode, onRefresh }) {
  const nowIso = new Date().toISOString().slice(0, 16);
  const nextMonthIso = new Date(Date.now() + 30 * 86400 * 1000).toISOString().slice(0, 16);

  const [adForm, setAdForm] = useState({
    publicId: '',
    title: '',
    advertiserName: '',
    placement: 'BANNER_HOME',
    mediaType: 'IMAGE',
    mediaUrl: '',
    clickThroughUrl: '',
    durationSeconds: 15,
    skipAfterSeconds: 5,
    status: 'ACTIVE',
    startAt: nowIso,
    endAt: nextMonthIso
  });

  const [notifForm, setNotifForm] = useState({
    title: '',
    body: '',
    kind: 'NEW_MOVIE',
    targetMovieId: ''
  });

  const [feedback, setFeedback] = useState('');

  async function handleSaveAd(e) {
    e.preventDefault();
    setFeedback('');
    try {
      await adminApi.saveAd({
        ...(adForm.publicId ? { publicId: adForm.publicId } : {}),
        title: adForm.title,
        advertiserName: adForm.advertiserName,
        placement: adForm.placement,
        mediaType: adForm.mediaType,
        mediaUrl: adForm.mediaUrl,
        clickThroughUrl: adForm.clickThroughUrl || undefined,
        durationSeconds: Number(adForm.durationSeconds),
        skipAfterSeconds: Number(adForm.skipAfterSeconds),
        status: adForm.status,
        startAt: new Date(adForm.startAt).toISOString(),
        endAt: new Date(adForm.endAt).toISOString()
      });
      setAdForm({ ...adForm, publicId: '', title: '', advertiserName: '', mediaUrl: '', clickThroughUrl: '' });
      setFeedback('Ad campaign saved.');
      await onRefresh();
    } catch (err) {
      setFeedback(`Ad save failed: ${err.message}`);
    }
  }

  async function handleSendNotification(e) {
    e.preventDefault();
    setFeedback('');
    try {
      const res = await adminApi.sendNotification({
        title: notifForm.title,
        body: notifForm.body,
        kind: notifForm.kind,
        targetMovieId: notifForm.targetMovieId || undefined
      });
      setNotifForm({ title: '', body: '', kind: 'NEW_MOVIE', targetMovieId: '' });
      setFeedback(`Notification dispatched to ${res.sent} registered users.`);
    } catch (err) {
      setFeedback(`Notification failed: ${err.message}`);
    }
  }

  return (
    <div className="panel-stack">
      {feedback && <div className="card alert info">{feedback}</div>}

      {mode === 'ads' && (
        <div className="two-col">
          <section className="card">
            <h3>Create / Edit Ad Campaign</h3>
            <p className="muted-copy" style={{ marginTop: 6 }}>
              Mid-roll playback rules: first break at 10:00, 12:00 min spacing, max 3/session, none in final 10:00.
            </p>
            <form onSubmit={handleSaveAd} className="form-stack" style={{ marginTop: 12 }}>
              <label className="field">
                <span>Campaign Title</span>
                <input required value={adForm.title} onChange={(e) => setAdForm({ ...adForm, title: e.target.value })} />
              </label>
              <label className="field">
                <span>Advertiser Name</span>
                <input
                  required
                  value={adForm.advertiserName}
                  onChange={(e) => setAdForm({ ...adForm, advertiserName: e.target.value })}
                />
              </label>
              <div className="grid-2">
                <label className="field">
                  <span>Placement</span>
                  <select value={adForm.placement} onChange={(e) => setAdForm({ ...adForm, placement: e.target.value })}>
                    <option value="BANNER_HOME">Banner — Home</option>
                    <option value="BANNER_DETAILS">Banner — Details</option>
                    <option value="VIDEO_PREROLL">Video — Pre-roll</option>
                    <option value="VIDEO_MIDROLL">Video — Mid-roll</option>
                  </select>
                </label>
                <label className="field">
                  <span>Media Type</span>
                  <select value={adForm.mediaType} onChange={(e) => setAdForm({ ...adForm, mediaType: e.target.value })}>
                    <option value="IMAGE">Image</option>
                    <option value="VIDEO">MP4 Video</option>
                  </select>
                </label>
              </div>
              <label className="field">
                <span>Creative Media URL (https)</span>
                <input
                  type="url"
                  required
                  value={adForm.mediaUrl}
                  onChange={(e) => setAdForm({ ...adForm, mediaUrl: e.target.value })}
                />
              </label>
              <label className="field">
                <span>Click-Through URL (optional https)</span>
                <input
                  type="url"
                  value={adForm.clickThroughUrl}
                  onChange={(e) => setAdForm({ ...adForm, clickThroughUrl: e.target.value })}
                />
              </label>
              <div className="grid-2">
                <label className="field">
                  <span>Duration (sec)</span>
                  <input
                    type="number"
                    min="1"
                    max="120"
                    value={adForm.durationSeconds}
                    onChange={(e) => setAdForm({ ...adForm, durationSeconds: e.target.value })}
                  />
                </label>
                <label className="field">
                  <span>Skip After (sec)</span>
                  <input
                    type="number"
                    min="0"
                    max="60"
                    value={adForm.skipAfterSeconds}
                    onChange={(e) => setAdForm({ ...adForm, skipAfterSeconds: e.target.value })}
                  />
                </label>
              </div>
              <div className="grid-2">
                <label className="field">
                  <span>Start Window</span>
                  <input
                    type="datetime-local"
                    required
                    value={adForm.startAt}
                    onChange={(e) => setAdForm({ ...adForm, startAt: e.target.value })}
                  />
                </label>
                <label className="field">
                  <span>End Window</span>
                  <input
                    type="datetime-local"
                    required
                    value={adForm.endAt}
                    onChange={(e) => setAdForm({ ...adForm, endAt: e.target.value })}
                  />
                </label>
              </div>
              <button type="submit" className="btn-primary">Save Campaign</button>
            </form>
          </section>

          <section className="card">
            <h3>Active &amp; Scheduled Campaigns ({ads.length})</h3>
            {ads.length === 0 ? (
              <p className="muted-copy" style={{ marginTop: 12 }}>
                Zero campaigns configured. Android playback runs cleanly with zero ads.
              </p>
            ) : (
              <div className="table-wrap" style={{ marginTop: 12 }}>
                <table className="data-table">
                  <thead>
                    <tr>
                      <th>Campaign</th>
                      <th>Placement</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {ads.map((c) => (
                      <tr key={c.publicId}>
                        <td>
                          <strong>{c.title}</strong>
                          <div className="muted-copy">{c.advertiserName}</div>
                        </td>
                        <td><code>{c.placement}</code></td>
                        <td>
                          <span className={`pill ${c.status === 'ACTIVE' ? 'success' : 'warning'}`}>{c.status}</span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>
      )}

      {mode === 'notifications' && (
        <section className="card" style={{ maxWidth: 640 }}>
          <h3>Dispatch FCM Push Notification</h3>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Respects each user&apos;s opt-in notification preference and opens the targeted movie or account destination directly.
          </p>
          <form onSubmit={handleSendNotification} className="form-stack" style={{ marginTop: 14 }}>
            <label className="field">
              <span>Title</span>
              <input
                required
                value={notifForm.title}
                onChange={(e) => setNotifForm({ ...notifForm, title: e.target.value })}
                placeholder="Now available to watch"
              />
            </label>
            <label className="field">
              <span>Message Body</span>
              <textarea
                required
                rows={3}
                value={notifForm.body}
                onChange={(e) => setNotifForm({ ...notifForm, body: e.target.value })}
                placeholder="Authorized movie has been published and queued for personal channels."
              />
            </label>
            <div className="grid-2">
              <label className="field">
                <span>Kind</span>
                <select value={notifForm.kind} onChange={(e) => setNotifForm({ ...notifForm, kind: e.target.value })}>
                  <option value="NEW_MOVIE">New Movie</option>
                  <option value="RECOMMENDATION">Recommendation</option>
                  <option value="FAVORITE_UPDATE">Favorite Update</option>
                  <option value="TELEGRAM_ACCOUNT">Account Notice</option>
                </select>
              </label>
              <label className="field">
                <span>Target Movie (Deep-Link)</span>
                <select
                  value={notifForm.targetMovieId}
                  onChange={(e) => setNotifForm({ ...notifForm, targetMovieId: e.target.value })}
                >
                  <option value="">None (open Notifications)</option>
                  {movies.map((m) => (
                    <option key={m.publicId} value={m.publicId}>
                      {m.title}
                    </option>
                  ))}
                </select>
              </label>
            </div>
            <button type="submit" className="btn-primary">Send Push Notification</button>
          </form>
        </section>
      )}
    </div>
  );
}
