import React, { useCallback, useEffect, useState } from 'react';
import { useOutletContext, useSearchParams } from 'react-router-dom';
import { adminApi } from '../api/client.js';

export default function NotificationsPage() {
  const { showToast } = useOutletContext();
  const [searchParams] = useSearchParams();
  const presetUserId = searchParams.get('userId') || '';

  const [movies, setMovies] = useState([]);
  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);

  const [form, setForm] = useState({
    title: '',
    body: '',
    kind: 'NEW_MOVIE',
    targetMovieId: '',
    userId: presetUserId
  });

  useEffect(() => {
    if (presetUserId) {
      setForm((prev) => ({
        ...prev,
        userId: presetUserId,
        kind: prev.kind === 'NEW_MOVIE' ? 'TELEGRAM_ACCOUNT' : prev.kind
      }));
    }
  }, [presetUserId]);

  const loadTargets = useCallback(async () => {
    setLoading(true);
    try {
      const [mvRes, usRes] = await Promise.all([adminApi.listMovies(), adminApi.listUsers()]);
      setMovies(mvRes.movies || []);
      setUsers(usRes.users || []);
    } catch (err) {
      showToast(err.message || 'Could not load movies or users.', 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadTargets();
  }, [loadTargets]);

  async function handleSubmit(e) {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await adminApi.sendNotification({
        title: form.title.trim(),
        body: form.body.trim(),
        kind: form.kind,
        targetMovieId: form.targetMovieId || undefined,
        userId: form.userId || undefined
      });
      showToast(
        form.userId
          ? `Notification sent to selected user (${res.sent} dispatched).`
          : `Notification broadcast to ${res.sent} registered user(s).`
      );
      setForm((prev) => ({ ...prev, title: '', body: '' }));
    } catch (err) {
      showToast(err.message || 'Notification dispatch failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="panel-stack">
      <section className="card" style={{ maxWidth: 680 }}>
        <div className="topbar">
          <div>
            <h3>Dispatch Push Notification</h3>
            <p className="muted-copy" style={{ marginTop: 4 }}>
              Sends FCM alerts (respecting opt-in preferences) and stores an in-app notification record.
            </p>
          </div>
          {loading && <span className="pill warning">Loading targets...</span>}
        </div>

        <form onSubmit={handleSubmit} className="form-stack" style={{ marginTop: 16 }}>
          <label className="field">
            <span>Notification Title *</span>
            <input
              required
              minLength={2}
              maxLength={140}
              value={form.title}
              onChange={(e) => setForm({ ...form, title: e.target.value })}
              placeholder="Now available to stream"
            />
          </label>

          <label className="field">
            <span>Message Body *</span>
            <textarea
              required
              minLength={2}
              maxLength={500}
              rows={3}
              value={form.body}
              onChange={(e) => setForm({ ...form, body: e.target.value })}
              placeholder="New movie added to MovieOrbit and queued for your personal Telegram channel."
            />
          </label>

          <div className="grid-2">
            <label className="field">
              <span>Notification Kind</span>
              <select value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value })}>
                <option value="NEW_MOVIE">New Movie</option>
                <option value="ANNOUNCEMENT">Announcement / Broadcast</option>
                <option value="RECOMMENDATION">Recommendation</option>
                <option value="FAVORITE_UPDATE">Favorite Update</option>
                <option value="TELEGRAM_ACCOUNT">Account Notice</option>
                <option value="DOWNLOAD_COMPLETE">Download Notice</option>
              </select>
            </label>

            <label className="field">
              <span>Target Audience</span>
              <select value={form.userId} onChange={(e) => setForm({ ...form, userId: e.target.value })}>
                <option value="">All Registered Users ({users.length})</option>
                {users.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.displayName} ({u.username ? `@${u.username}` : u.id})
                  </option>
                ))}
              </select>
            </label>
          </div>

          <label className="field">
            <span>Deep-Link Movie (optional)</span>
            <select value={form.targetMovieId} onChange={(e) => setForm({ ...form, targetMovieId: e.target.value })}>
              <option value="">None (open Notifications inbox)</option>
              {movies.map((m) => (
                <option key={m.publicId} value={m.publicId}>
                  {m.title} ({m.status})
                </option>
              ))}
            </select>
          </label>

          <div className="action-row" style={{ marginTop: 4 }}>
            <button type="submit" className="btn-primary" disabled={busy}>
              {busy ? 'Sending...' : form.userId ? 'Send to Selected User' : 'Broadcast Notification'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
