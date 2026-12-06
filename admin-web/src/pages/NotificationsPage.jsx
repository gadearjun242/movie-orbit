import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useOutletContext, useSearchParams } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';

const SEGMENTS = [
  { id: 'ALL', label: 'All Active Users' },
  { id: 'SINGLE_USER', label: 'Specific User' },
  { id: 'GENRE', label: 'By Favorite Genre' },
  { id: 'LANGUAGE', label: 'By Preferred Language' },
  { id: 'CONNECTED_CHANNEL', label: 'Users with Linked Channel' },
  { id: 'UNFINISHED_WATCH', label: 'Unfinished Watchers' },
  { id: 'RECOMMENDATIONS_OPTED_IN', label: 'Recommendations Opted-In' }
];

const DEEP_LINK_PRESETS = [
  { label: 'Auto (Linked Movie or Kind Default)', value: '' },
  { label: 'Home Screen', value: 'movieorbit://home' },
  { label: 'Movies Browse', value: 'movieorbit://movies' },
  { label: 'Watch History (Continue Watching)', value: 'movieorbit://history' },
  { label: 'Offline Downloads', value: 'movieorbit://downloads' },
  { label: 'Favorites', value: 'movieorbit://favorites' },
  { label: 'Notifications Inbox', value: 'movieorbit://notifications' },
  { label: 'Telegram Account', value: 'movieorbit://telegram' }
];

const KIND_FILTERS = ['ALL', 'NEW_MOVIE', 'RECOMMENDATION', 'ANNOUNCEMENT', 'FAVORITE_UPDATE', 'TELEGRAM_ACCOUNT', 'DOWNLOAD_COMPLETE'];

function renderPreviewText(text, sampleUser, selectedMovie, segmentGenre) {
  const fullName = sampleUser?.displayName || 'Alex Rivera';
  const firstName = fullName.split(/\s+/)[0] || 'Alex';
  const movieTitle = selectedMovie?.title || 'Orbital Horizon';
  const movieYear = selectedMovie?.releaseYear ? String(selectedMovie.releaseYear) : '2025';
  const genre = segmentGenre || (selectedMovie?.genres && selectedMovie.genres[0]) || 'Sci-Fi';
  return String(text || '')
    .replace(/\{\{\s*displayName\s*\}\}/gi, fullName)
    .replace(/\{\{\s*firstName\s*\}\}/gi, firstName)
    .replace(/\{\{\s*movieTitle\s*\}\}/gi, movieTitle)
    .replace(/\{\{\s*movieYear\s*\}\}/gi, movieYear)
    .replace(/\{\{\s*genre\s*\}\}/gi, genre);
}

export default function NotificationsPage() {
  const { showToast } = useOutletContext();
  const [searchParams] = useSearchParams();
  const presetUserId = searchParams.get('userId') || '';

  const [activeTab, setActiveTab] = useState('composer');
  const [movies, setMovies] = useState([]);
  const [users, setUsers] = useState([]);
  const [templates, setTemplates] = useState([]);
  const [tokens, setTokens] = useState(['{{firstName}}', '{{displayName}}', '{{movieTitle}}', '{{movieYear}}', '{{genre}}']);
  const [history, setHistory] = useState([]);
  const [diagnostics, setDiagnostics] = useState(null);
  const [historyKindFilter, setHistoryKindFilter] = useState('ALL');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [activeField, setActiveField] = useState('body');
  const [selectedTemplateId, setSelectedTemplateId] = useState('');

  const [form, setForm] = useState({
    title: '',
    body: '',
    kind: 'NEW_MOVIE',
    segment: presetUserId ? 'SINGLE_USER' : 'ALL',
    segmentValue: '',
    userId: presetUserId,
    targetMovieId: '',
    targetRoute: '',
    imageUrl: ''
  });

  const [recOptions, setRecOptions] = useState({
    cooldownDays: 7,
    includeContinueWatching: true,
    maxUsers: 200
  });
  const [recPreview, setRecPreview] = useState(null);
  const [recBusy, setRecBusy] = useState(false);

  useEffect(() => {
    if (presetUserId) {
      setForm((prev) => ({
        ...prev,
        segment: 'SINGLE_USER',
        userId: presetUserId,
        kind: prev.kind === 'NEW_MOVIE' ? 'TELEGRAM_ACCOUNT' : prev.kind
      }));
    }
  }, [presetUserId]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [mvRes, usRes, tplRes, histRes] = await Promise.all([
        adminApi.listMovies(),
        adminApi.listUsers(),
        adminApi.getNotificationTemplates().catch(() => ({ templates: [], tokens: [] })),
        adminApi.getNotificationHistory(historyKindFilter).catch(() => ({ notifications: [], diagnostics: null }))
      ]);
      setMovies(mvRes.movies || []);
      setUsers(usRes.users || []);
      if (tplRes.templates?.length) setTemplates(tplRes.templates);
      if (tplRes.tokens?.length) setTokens(tplRes.tokens);
      setHistory(histRes.notifications || []);
      setDiagnostics(histRes.diagnostics || null);
    } catch (err) {
      showToast(err.message || 'Could not load notification studio data.', 'error');
    } finally {
      setLoading(false);
    }
  }, [historyKindFilter, showToast]);

  useEffect(() => {
    loadAll();
  }, [loadAll]);

  const availableGenres = useMemo(() => {
    const set = new Set();
    movies.forEach((m) => (m.genres || []).forEach((g) => set.add(g)));
    users.forEach((u) => (u.favoriteGenres || []).forEach((g) => set.add(g)));
    return Array.from(set).sort();
  }, [movies, users]);

  const availableLanguages = useMemo(() => {
    const set = new Set(['English', 'Hindi', 'Spanish', 'French', 'Japanese', 'Korean']);
    movies.forEach((m) => { if (m.language) set.add(m.language); });
    users.forEach((u) => (u.preferredLanguages || []).forEach((l) => set.add(l)));
    return Array.from(set).sort();
  }, [movies, users]);

  const selectedMovie = useMemo(
    () => movies.find((m) => m.publicId === form.targetMovieId) || null,
    [movies, form.targetMovieId]
  );

  const selectedUser = useMemo(
    () => users.find((u) => u.id === form.userId) || users[0] || null,
    [users, form.userId]
  );

  function applyTemplate(tpl) {
    setSelectedTemplateId(tpl.id);
    setForm((prev) => ({
      ...prev,
      title: tpl.title,
      body: tpl.body,
      kind: tpl.kind || prev.kind,
      segment: presetUserId ? 'SINGLE_USER' : (tpl.segment || 'ALL'),
      targetRoute: tpl.targetRoute || ''
    }));
  }

  function insertToken(token) {
    setForm((prev) => ({
      ...prev,
      [activeField]: `${prev[activeField]}${prev[activeField] ? ' ' : ''}${token}`
    }));
  }

  function handleMovieChange(movieId) {
    const mv = movies.find((m) => m.publicId === movieId);
    setForm((prev) => ({
      ...prev,
      targetMovieId: movieId,
      imageUrl: mv?.posterUrl || mv?.backdropUrl || prev.imageUrl,
      targetRoute: movieId ? `movieorbit://movie/${movieId}` : prev.targetRoute
    }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    if (form.segment === 'SINGLE_USER' && !form.userId) {
      showToast('Select a specific user to send this notification.', 'error');
      return;
    }
    if ((form.segment === 'GENRE' || form.segment === 'LANGUAGE') && !form.segmentValue.trim()) {
      showToast(`Select or enter a target ${form.segment.toLowerCase()}.`, 'error');
      return;
    }
    setBusy(true);
    try {
      const res = await adminApi.sendNotification({
        title: form.title.trim(),
        body: form.body.trim(),
        kind: form.kind,
        segment: form.segment,
        segmentValue: form.segmentValue.trim() || undefined,
        userId: form.segment === 'SINGLE_USER' ? form.userId : undefined,
        targetMovieId: form.targetMovieId || undefined,
        targetRoute: form.targetRoute.trim() || undefined,
        imageUrl: form.imageUrl.trim() || undefined
      });
      showToast(
        `Notification dispatched to ${res.sent ?? 0} user(s) (${res.fcmDispatchedCount ?? 0} FCM device push).`
      );
      setForm((prev) => ({ ...prev, title: '', body: '' }));
      setSelectedTemplateId('');
      await loadAll();
    } catch (err) {
      showToast(err.message || 'Notification dispatch failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function runRecommendations(dryRun) {
    setRecBusy(true);
    try {
      const res = await adminApi.runRecommendationNotifications({
        dryRun,
        cooldownDays: Number(recOptions.cooldownDays) || 0,
        includeContinueWatching: recOptions.includeContinueWatching,
        maxUsers: Number(recOptions.maxUsers) || 200
      });
      setRecPreview(res);
      if (dryRun) {
        showToast(`Preview ready: ${res.matchedUsers ?? 0} of ${res.eligibleUsers ?? 0} eligible users matched.`);
      } else {
        showToast(
          `Dispatched ${res.sent ?? 0} personalized recommendation alert(s) (${res.fcmDispatched ?? 0} FCM pushes).`
        );
        await loadAll();
      }
    } catch (err) {
      showToast(err.message || 'Recommendation dispatch failed.', 'error');
    } finally {
      setRecBusy(false);
    }
  }

  const previewTitle = renderPreviewText(
    form.title || 'New on MovieOrbit: {{movieTitle}}',
    selectedUser,
    selectedMovie,
    form.segment === 'GENRE' ? form.segmentValue : ''
  );
  const previewBody = renderPreviewText(
    form.body || 'Hey {{firstName}}, stream or download {{movieTitle}} now.',
    selectedUser,
    selectedMovie,
    form.segment === 'GENRE' ? form.segmentValue : ''
  );
  const previewThumb = isSafeWebUrl(form.imageUrl)
    ? form.imageUrl
    : (isSafeWebUrl(selectedMovie?.posterUrl) ? selectedMovie.posterUrl : '');

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <div className="segmented-tabs" role="tablist" aria-label="Notification Studio Sections">
          <button
            type="button"
            className={`segmented-tab ${activeTab === 'composer' ? 'active' : ''}`}
            onClick={() => setActiveTab('composer')}
          >
            Dynamic Notification Builder
          </button>
          <button
            type="button"
            className={`segmented-tab ${activeTab === 'recommendations' ? 'active' : ''}`}
            onClick={() => setActiveTab('recommendations')}
          >
            Personalized Interest Engine
          </button>
          <button
            type="button"
            className={`segmented-tab ${activeTab === 'history' ? 'active' : ''}`}
            onClick={() => setActiveTab('history')}
          >
            History &amp; FCM Diagnostics ({history.length})
          </button>
        </div>

        <div className="action-row">
          <span className={`pill ${diagnostics?.fcmConfigured ? 'success' : 'warning'}`}>
            FCM: {diagnostics?.fcmConfigured ? 'Live' : 'Pending SA'}
          </span>
          <span className="pill info">
            {diagnostics?.registeredTokens ?? 0} device token(s)
          </span>
        </div>
      </div>

      {activeTab === 'composer' && (
        <div className="panel-stack">
          {templates.length > 0 && (
            <section className="card">
              <div className="topbar" style={{ marginBottom: 10 }}>
                <div>
                  <h3>Quick Dynamic Templates</h3>
                  <p className="muted-copy">Click any preset to populate placeholders like {'{{firstName}}'} and {'{{movieTitle}}'}.</p>
                </div>
                {loading && <span className="pill warning">Loading targets...</span>}
              </div>
              <div className="template-grid">
                {templates.map((tpl) => (
                  <button
                    key={tpl.id}
                    type="button"
                    className={`template-card ${selectedTemplateId === tpl.id ? 'selected' : ''}`}
                    onClick={() => applyTemplate(tpl)}
                  >
                    <span className="pill info" style={{ alignSelf: 'flex-start' }}>{tpl.kind}</span>
                    <strong>{tpl.label}</strong>
                    <span className="muted-copy" style={{ fontSize: '0.78rem' }}>{tpl.title}</span>
                  </button>
                ))}
              </div>
            </section>
          )}

          <div className="two-col">
            <section className="card">
              <h3>Compose Dynamic Notification</h3>
              <p className="muted-copy" style={{ marginTop: 4 }}>
                Personalizes placeholders per recipient, respects opt-in preferences, and dispatches both FCM push &amp; in-app alerts.
              </p>

              <div className="token-chip-row" style={{ marginTop: 12 }}>
                <span className="muted-copy" style={{ fontSize: '0.78rem' }}>Insert token into {activeField}:</span>
                {tokens.map((tok) => (
                  <button key={tok} type="button" className="token-chip" onClick={() => insertToken(tok)}>
                    + {tok}
                  </button>
                ))}
              </div>

              <form onSubmit={handleSubmit} className="form-stack" style={{ marginTop: 14 }}>
                <label className="field">
                  <span>Notification Title *</span>
                  <input
                    required
                    minLength={2}
                    maxLength={140}
                    value={form.title}
                    onFocus={() => setActiveField('title')}
                    onChange={(e) => setForm({ ...form, title: e.target.value })}
                    placeholder="Now Streaming: {{movieTitle}}"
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
                    onFocus={() => setActiveField('body')}
                    onChange={(e) => setForm({ ...form, body: e.target.value })}
                    placeholder="Hey {{firstName}}, check out {{movieTitle}} tonight on MovieOrbit."
                  />
                </label>

                <div className="grid-2">
                  <label className="field">
                    <span>Notification Kind</span>
                    <select value={form.kind} onChange={(e) => setForm({ ...form, kind: e.target.value })}>
                      <option value="NEW_MOVIE">New Movie</option>
                      <option value="RECOMMENDATION">Personalized Recommendation</option>
                      <option value="ANNOUNCEMENT">Announcement / Broadcast</option>
                      <option value="FAVORITE_UPDATE">Favorite Update</option>
                      <option value="TELEGRAM_ACCOUNT">Account Notice</option>
                      <option value="DOWNLOAD_COMPLETE">Download Notice</option>
                    </select>
                  </label>

                  <label className="field">
                    <span>Audience Segment</span>
                    <select
                      value={form.segment}
                      onChange={(e) => setForm({ ...form, segment: e.target.value, segmentValue: '', userId: e.target.value === 'SINGLE_USER' ? form.userId : '' })}
                    >
                      {SEGMENTS.map((seg) => (
                        <option key={seg.id} value={seg.id}>{seg.label}</option>
                      ))}
                    </select>
                  </label>
                </div>

                {form.segment === 'SINGLE_USER' && (
                  <label className="field">
                    <span>Select Target User *</span>
                    <select value={form.userId} onChange={(e) => setForm({ ...form, userId: e.target.value })}>
                      <option value="">Choose a user...</option>
                      {users.map((u) => (
                        <option key={u.id} value={u.id}>
                          {u.displayName} ({u.username ? `@${u.username}` : u.id}) · {u.fcmTokensCount || 0} FCM
                        </option>
                      ))}
                    </select>
                  </label>
                )}

                {form.segment === 'GENRE' && (
                  <label className="field">
                    <span>Target Favorite Genre *</span>
                    <select value={form.segmentValue} onChange={(e) => setForm({ ...form, segmentValue: e.target.value })}>
                      <option value="">Select genre...</option>
                      {availableGenres.map((g) => (
                        <option key={g} value={g}>{g}</option>
                      ))}
                    </select>
                  </label>
                )}

                {form.segment === 'LANGUAGE' && (
                  <label className="field">
                    <span>Target Preferred Language *</span>
                    <select value={form.segmentValue} onChange={(e) => setForm({ ...form, segmentValue: e.target.value })}>
                      <option value="">Select language...</option>
                      {availableLanguages.map((lang) => (
                        <option key={lang} value={lang}>{lang}</option>
                      ))}
                    </select>
                  </label>
                )}

                <div className="grid-2">
                  <label className="field">
                    <span>Deep-Link Movie (optional)</span>
                    <select value={form.targetMovieId} onChange={(e) => handleMovieChange(e.target.value)}>
                      <option value="">None</option>
                      {movies.map((m) => (
                        <option key={m.publicId} value={m.publicId}>
                          {m.title} ({m.status})
                        </option>
                      ))}
                    </select>
                  </label>

                  <label className="field">
                    <span>App Destination Route</span>
                    <select
                      value={DEEP_LINK_PRESETS.some((p) => p.value === form.targetRoute) ? form.targetRoute : '__custom'}
                      onChange={(e) => {
                        const val = e.target.value;
                        if (val !== '__custom') setForm({ ...form, targetRoute: val });
                      }}
                    >
                      {DEEP_LINK_PRESETS.map((p) => (
                        <option key={p.value || 'auto'} value={p.value}>{p.label}</option>
                      ))}
                      {form.targetMovieId && (
                        <option value={`movieorbit://movie/${form.targetMovieId}`}>
                          Open Movie: {selectedMovie?.title || form.targetMovieId}
                        </option>
                      )}
                      <option value="__custom">Custom movieorbit:// route</option>
                    </select>
                  </label>
                </div>

                <label className="field">
                  <span>Custom Deep-Link URL (movieorbit://...)</span>
                  <input
                    value={form.targetRoute}
                    onChange={(e) => setForm({ ...form, targetRoute: e.target.value })}
                    placeholder="movieorbit://movies or movieorbit://movie/..."
                  />
                </label>

                <label className="field">
                  <span>Rich Banner / Poster Image URL (optional https)</span>
                  <input
                    type="url"
                    value={form.imageUrl}
                    onChange={(e) => setForm({ ...form, imageUrl: e.target.value })}
                    placeholder="https://..."
                  />
                </label>

                <div className="action-row" style={{ marginTop: 4 }}>
                  <button type="submit" className="btn-primary" disabled={busy}>
                    {busy ? 'Sending...' : 'Dispatch Dynamic Notification'}
                  </button>
                </div>
              </form>
            </section>

            <section className="panel-stack">
              <div className="card">
                <h3>Live Android Push Preview</h3>
                <p className="muted-copy" style={{ marginTop: 4, marginBottom: 14 }}>
                  Preview rendered with sample user <strong>{selectedUser?.displayName || 'Alex Rivera'}</strong>
                </p>

                <div className="push-preview-card">
                  <div className="push-preview-header">
                    <div className="push-preview-app">
                      <span className="push-preview-dot">M</span>
                      <span>MovieOrbit</span>
                    </div>
                    <span>now · {form.kind}</span>
                  </div>
                  <div className="push-preview-body">
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <strong style={{ display: 'block', fontSize: '0.98rem', marginBottom: 4 }}>
                        {previewTitle}
                      </strong>
                      <p className="muted-copy" style={{ fontSize: '0.86rem', color: 'var(--text-secondary)' }}>
                        {previewBody}
                      </p>
                      <div style={{ marginTop: 8 }}>
                        <code>{form.targetRoute || 'movieorbit://notifications'}</code>
                      </div>
                    </div>
                    {previewThumb && (
                      <img src={previewThumb} alt="Push thumbnail" className="push-preview-thumb" />
                    )}
                  </div>
                </div>
              </div>

              <div className="card">
                <h4>Automated Push Triggers Active</h4>
                <ul className="checklist" style={{ marginTop: 10 }}>
                  <li>
                    <span>New Movie Publish Auto-Alert</span>
                    <span className="pill success">Interest-Aware</span>
                  </li>
                  <li>
                    <span>Watch History Recommendations</span>
                    <span className="pill info">On-Demand + Cron</span>
                  </li>
                  <li>
                    <span>Opt-Out &amp; Cooldown Guard</span>
                    <span className="pill success">Enforced</span>
                  </li>
                </ul>
              </div>
            </section>
          </div>
        </div>
      )}

      {activeTab === 'recommendations' && (
        <div className="panel-stack">
          <section className="card">
            <div className="topbar">
              <div>
                <h3>Interest &amp; Watch-History Recommendation Engine</h3>
                <p className="muted-copy" style={{ marginTop: 4 }}>
                  Scores published movies per user using favorite genres, preferred languages, saved favorites,
                  watch history completion, and unfinished Continue Watching films — skipping movies notified recently.
                </p>
              </div>
              <span className="pill info">{diagnostics?.optedInUsers ?? 0} opted-in</span>
            </div>

            <div className="grid-2" style={{ marginTop: 16 }}>
              <label className="field">
                <span>Duplicate Cooldown Window (days)</span>
                <input
                  type="number"
                  min="0"
                  max="90"
                  value={recOptions.cooldownDays}
                  onChange={(e) => setRecOptions({ ...recOptions, cooldownDays: e.target.value })}
                />
              </label>

              <label className="field">
                <span>Max Users per Batch</span>
                <input
                  type="number"
                  min="1"
                  max="1000"
                  value={recOptions.maxUsers}
                  onChange={(e) => setRecOptions({ ...recOptions, maxUsers: e.target.value })}
                />
              </label>
            </div>

            <label className="checkbox-field" style={{ marginTop: 8 }}>
              <input
                type="checkbox"
                checked={recOptions.includeContinueWatching}
                onChange={(e) => setRecOptions({ ...recOptions, includeContinueWatching: e.target.checked })}
              />
              <span>Include "Continue Watching" nudges for users with unfinished films when no fresh release matches</span>
            </label>

            <div className="action-row" style={{ marginTop: 16 }}>
              <button
                type="button"
                className="btn-secondary"
                disabled={recBusy}
                onClick={() => runRecommendations(true)}
              >
                {recBusy ? 'Analyzing...' : 'Preview Matches (Dry Run)'}
              </button>
              <button
                type="button"
                className="btn-primary"
                disabled={recBusy}
                onClick={() => runRecommendations(false)}
              >
                {recBusy ? 'Sending...' : 'Dispatch Personalized Alerts Now'}
              </button>
            </div>
          </section>

          {recPreview && (
            <section className="card">
              <div className="topbar">
                <h3>{recPreview.dryRun ? 'Dry-Run Match Preview' : 'Last Recommendation Dispatch Result'}</h3>
                <div className="action-row">
                  <span className="pill info">Eligible: {recPreview.eligibleUsers ?? 0}</span>
                  <span className="pill success">Matched: {recPreview.matchedUsers ?? 0}</span>
                  {!recPreview.dryRun && (
                    <span className="pill success">Sent: {recPreview.sent ?? 0} ({recPreview.fcmDispatched ?? 0} FCM)</span>
                  )}
                </div>
              </div>

              {(recPreview.previews || []).length === 0 ? (
                <p className="muted-copy" style={{ marginTop: 12 }}>
                  No new unmatched movie recommendations found within the current cooldown window. Lower cooldown days or publish new films.
                </p>
              ) : (
                <div className="panel-stack" style={{ marginTop: 14 }}>
                  {recPreview.previews.map((item) => (
                    <div key={`${item.userId}_${item.movieId}`} className="tmdb-item">
                      <div style={{ flex: 1 }}>
                        <strong>{item.displayName} → {item.movieTitle}</strong>
                        <div className="muted-copy">{item.title}</div>
                        <div className="muted-copy" style={{ fontSize: '0.8rem' }}>{item.body}</div>
                      </div>
                      <span className="pill info">{item.reason}</span>
                    </div>
                  ))}
                </div>
              )}
            </section>
          )}
        </div>
      )}

      {activeTab === 'history' && (
        <div className="panel-stack">
          <div className="card filter-bar">
            <div className="pill-filter-row">
              {KIND_FILTERS.map((k) => (
                <button
                  key={k}
                  type="button"
                  className={`filter-chip ${historyKindFilter === k ? 'active' : ''}`}
                  onClick={() => setHistoryKindFilter(k)}
                >
                  {k}
                </button>
              ))}
            </div>
            <button type="button" className="btn-secondary small" onClick={loadAll} disabled={loading}>
              Refresh
            </button>
          </div>

          {loading ? (
            <div className="card"><p className="muted-copy">Loading notification history...</p></div>
          ) : history.length === 0 ? (
            <div className="card"><p className="muted-copy">No notifications dispatched for this filter yet.</p></div>
          ) : (
            <div className="panel-stack">
              {history.map((item) => (
                <article key={item.publicId} className="card">
                  <div className="topbar">
                    <div>
                      <strong>{item.title}</strong>
                      <div className="muted-copy">
                        To: <strong>{item.userDisplayName || item.userId}</strong> ·{' '}
                        {item.createdAt ? new Date(item.createdAt).toLocaleString() : '—'}
                      </div>
                    </div>
                    <div className="action-row">
                      <span className="pill info">{item.kind}</span>
                      <span className={`pill ${item.isRead ? 'success' : 'warning'}`}>
                        {item.isRead ? 'Read' : 'Unread'}
                      </span>
                    </div>
                  </div>
                  <p className="muted-copy" style={{ marginTop: 8 }}>{item.body}</p>
                  {item.targetRoute && (
                    <div style={{ marginTop: 6 }}>
                      <code>{item.targetRoute}</code>
                    </div>
                  )}
                </article>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
