import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useOutletContext, useParams } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

export default function UserDetailPage() {
  const { userId } = useParams();
  const navigate = useNavigate();
  const { showToast } = useOutletContext();

  const [detail, setDetail] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [showDeleteModal, setShowDeleteModal] = useState(false);

  const loadDetail = useCallback(async () => {
    setLoading(true);
    try {
      const res = await adminApi.getUserDetail(userId);
      setDetail(res);
    } catch (err) {
      showToast(err.message || 'Could not load user profile.', 'error');
      navigate('/users', { replace: true });
    } finally {
      setLoading(false);
    }
  }, [userId, navigate, showToast]);

  useEffect(() => {
    loadDetail();
  }, [loadDetail]);

  async function handleToggleStatus() {
    if (!detail?.user) return;
    const nextStatus = detail.user.accountStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    setBusy(true);
    try {
      await adminApi.updateUserStatus(detail.user.id, nextStatus);
      showToast(`User status updated to ${nextStatus}.`);
      await loadDetail();
    } catch (err) {
      showToast(err.message || 'Status update failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function handleRetryDelivery(d) {
    setBusy(true);
    try {
      await adminApi.retryDelivery(d.userId || userId, d.movieId);
      showToast(`Re-queued delivery for movie ${d.movieId}.`);
      await loadDetail();
    } catch (err) {
      showToast(err.message || 'Retry failed.', 'error');
    } finally {
      setBusy(false);
    }
  }

  async function confirmDelete() {
    setBusy(true);
    try {
      await adminApi.deleteUser(userId);
      showToast('User account deleted.');
      navigate('/users', { replace: true });
    } catch (err) {
      showToast(err.message || 'Delete failed.', 'error');
    } finally {
      setBusy(false);
      setShowDeleteModal(false);
    }
  }

  if (loading) {
    return <div className="card"><p className="muted-copy">Loading user profile...</p></div>;
  }
  if (!detail?.user) return null;

  const { user, channel, stats, preferences, deliveries = [] } = detail;

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <button type="button" className="btn-secondary small" onClick={() => navigate('/users')}>
          ← Back to Users
        </button>
        <div className="action-row">
          <button
            type="button"
            className="btn-secondary small"
            onClick={() => navigate(`/notifications?userId=${encodeURIComponent(user.id)}`)}
          >
            Send Push Notification
          </button>
          <button type="button" className="btn-secondary small" disabled={busy} onClick={handleToggleStatus}>
            {user.accountStatus === 'ACTIVE' ? 'Suspend User' : 'Reactivate User'}
          </button>
          <button type="button" className="btn-danger small" disabled={busy} onClick={() => setShowDeleteModal(true)}>
            Delete User
          </button>
        </div>
      </div>

      <section className="card">
        <div className="topbar">
          <div className="action-row">
            {isSafeWebUrl(user.avatarUrl) ? (
              <img src={user.avatarUrl} alt={user.displayName} className="user-avatar-lg" />
            ) : (
              <div className="user-avatar-lg placeholder">
                {(user.displayName || 'U').charAt(0).toUpperCase()}
              </div>
            )}
            <div>
              <h2>{user.displayName}</h2>
              <p className="muted-copy">
                {user.username ? `@${user.username}` : 'No username'} · ID: <code>{user.id}</code>
              </p>
              <p className="muted-copy">
                Joined: {user.createdAt ? new Date(user.createdAt).toLocaleString() : '—'} · Last active:{' '}
                {user.lastActiveAt ? new Date(user.lastActiveAt).toLocaleString() : '—'}
              </p>
            </div>
          </div>
          <span className={`pill ${user.accountStatus === 'ACTIVE' ? 'success' : 'error'}`}>
            {user.accountStatus}
          </span>
        </div>
      </section>

      <section className="kpi-grid">
        <div className="card">
          <div className="kpi-label">Devices Linked</div>
          <div className="kpi-value">{stats?.devicesCount ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Favorites</div>
          <div className="kpi-value">{stats?.favoritesCount ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Watched Titles</div>
          <div className="kpi-value">{stats?.watchedCount ?? 0}</div>
        </div>
        <div className="card">
          <div className="kpi-label">Channel Deliveries</div>
          <div className="kpi-value">{deliveries.length}</div>
        </div>
      </section>

      <div className="two-col">
        <section className="card">
          <h3>Telegram Personal Channel</h3>
          <ul className="checklist" style={{ marginTop: 12 }}>
            <li>
              <span>Channel Title</span>
              <strong>{channel?.channelTitle || 'MovieOrbit — My Movies'}</strong>
            </li>
            <li>
              <span>Setup Status</span>
              <span className={`pill ${channel?.status === 'READY' || channel?.status === 'ACTIVE' ? 'success' : 'warning'}`}>
                {channel?.status || 'NOT_CREATED'}
              </span>
            </li>
            <li>
              <span>Bot Permissions Verified</span>
              <span className={`pill ${channel?.botPermissionsVerified ? 'success' : 'warning'}`}>
                {channel?.botPermissionsVerified ? 'Verified' : 'Pending'}
              </span>
            </li>
          </ul>
        </section>

        <section className="card">
          <h3>User Preferences &amp; Push Reachability</h3>
          <ul className="checklist" style={{ marginTop: 12 }}>
            <li>
              <span>App Language</span>
              <strong>{preferences?.appLanguage || 'English'}</strong>
            </li>
            <li>
              <span>Preferred Languages</span>
              <span>{(preferences?.preferredLanguages || []).join(', ') || 'Any'}</span>
            </li>
            <li>
              <span>Favorite Genres</span>
              <span>{(preferences?.favoriteGenres || []).join(', ') || 'None selected'}</span>
            </li>
            <li>
              <span>Push Notifications</span>
              <span className={`pill ${preferences?.notificationsEnabled !== false ? 'success' : 'warning'}`}>
                {preferences?.notificationsEnabled !== false ? `Enabled (${stats?.fcmTokensCount ?? 0} token)` : 'Opted Out'}
              </span>
            </li>
            <li>
              <span>Personalized Recommendations</span>
              <span className={`pill ${preferences?.recommendationsConsent !== false ? 'success' : 'warning'}`}>
                {preferences?.recommendationsConsent !== false ? 'Enabled' : 'Opted Out'}
              </span>
            </li>
          </ul>
        </section>
      </div>

      <section className="card">
        <h3>User Delivery History ({deliveries.length})</h3>
        {deliveries.length === 0 ? (
          <p className="muted-copy" style={{ marginTop: 10 }}>No channel deliveries recorded for this user yet.</p>
        ) : (
          <div className="panel-stack" style={{ marginTop: 12 }}>
            {deliveries.map((d) => (
              <div key={`${d.userId}_${d.movieId}`} className="tmdb-item">
                <div style={{ flex: 1 }}>
                  <strong>Movie ID: <code>{d.movieId}</code></strong>
                  <div className="muted-copy">
                    Channel: <code>{d.telegramChannelId}</code> · Attempts: {d.attempts ?? 0}
                  </div>
                  {d.lastError && <div className="muted-copy" style={{ color: 'var(--status-error)' }}>{d.lastError}</div>}
                </div>
                <span className={`pill ${d.state === 'DELIVERED' ? 'success' : d.state === 'FAILED' ? 'error' : 'warning'}`}>
                  {d.state}
                </span>
                {d.state !== 'DELIVERED' && (
                  <button
                    type="button"
                    className="btn-secondary small"
                    disabled={busy}
                    onClick={() => handleRetryDelivery(d)}
                  >
                    Retry
                  </button>
                )}
              </div>
            ))}
          </div>
        )}
      </section>

      <ConfirmModal
        open={showDeleteModal}
        title="Delete User?"
        message={`Delete "${user.displayName}" permanently? This revokes their MovieOrbit access and clears their sync records.`}
        confirmLabel="Delete User"
        busy={busy}
        onConfirm={confirmDelete}
        onCancel={() => setShowDeleteModal(false)}
      />
    </div>
  );
}
