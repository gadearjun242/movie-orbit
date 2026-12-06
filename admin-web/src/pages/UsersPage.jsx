import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useOutletContext } from 'react-router-dom';
import { adminApi, isSafeWebUrl } from '../api/client.js';
import ConfirmModal from '../components/ConfirmModal.jsx';

const STATUS_FILTERS = ['ALL', 'ACTIVE', 'SUSPENDED'];

export default function UsersPage() {
  const navigate = useNavigate();
  const { showToast } = useOutletContext();

  const [users, setUsers] = useState([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [busyId, setBusyId] = useState('');
  const [deleteTarget, setDeleteTarget] = useState(null);

  const loadUsers = useCallback(async () => {
    setLoading(true);
    try {
      const res = await adminApi.listUsers();
      setUsers(res.users || []);
    } catch (err) {
      showToast(err.message || 'Failed to load users.', 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadUsers();
  }, [loadUsers]);

  const filteredUsers = useMemo(() => {
    const q = query.trim().toLowerCase();
    return users.filter((u) => {
      if (statusFilter !== 'ALL' && u.accountStatus !== statusFilter) return false;
      if (!q) return true;
      return (
        (u.displayName || '').toLowerCase().includes(q) ||
        (u.username || '').toLowerCase().includes(q) ||
        (u.id || '').toLowerCase().includes(q)
      );
    });
  }, [users, query, statusFilter]);

  async function handleToggleStatus(user) {
    const nextStatus = user.accountStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    setBusyId(user.id);
    try {
      await adminApi.updateUserStatus(user.id, nextStatus);
      showToast(`${user.displayName} is now ${nextStatus}.`);
      await loadUsers();
    } catch (err) {
      showToast(err.message || 'Could not update user status.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function confirmDelete() {
    if (!deleteTarget) return;
    setBusyId(deleteTarget.id);
    try {
      await adminApi.deleteUser(deleteTarget.id);
      showToast(`Deleted user "${deleteTarget.displayName}".`);
      setDeleteTarget(null);
      await loadUsers();
    } catch (err) {
      showToast(err.message || 'Could not delete user.', 'error');
    } finally {
      setBusyId('');
    }
  }

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <div className="inline-form" style={{ flex: '1 1 260px' }}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search users by name, @username, or ID..."
          />
        </div>
        <button type="button" className="btn-secondary" onClick={loadUsers} disabled={loading}>
          Refresh
        </button>
      </div>

      <div className="pill-filter-row">
        {STATUS_FILTERS.map((st) => (
          <button
            key={st}
            type="button"
            className={`filter-chip ${statusFilter === st ? 'active' : ''}`}
            onClick={() => setStatusFilter(st)}
          >
            {st}
          </button>
        ))}
      </div>

      {loading ? (
        <div className="card"><p className="muted-copy">Loading registered users...</p></div>
      ) : filteredUsers.length === 0 ? (
        <div className="card"><p className="muted-copy">No Telegram users match this filter.</p></div>
      ) : (
        <div className="panel-stack">
          {filteredUsers.map((u) => {
            const busy = busyId === u.id;
            return (
              <article key={u.id} className="card">
                <div className="topbar">
                  <div className="action-row">
                    {isSafeWebUrl(u.avatarUrl) ? (
                      <img src={u.avatarUrl} alt={u.displayName} className="user-avatar-sm" />
                    ) : (
                      <div className="user-avatar-sm placeholder">
                        {(u.displayName || 'U').charAt(0).toUpperCase()}
                      </div>
                    )}
                    <div>
                      <strong>{u.displayName}</strong>
                      <div className="muted-copy">
                        {u.username ? `@${u.username}` : u.id} · Last active:{' '}
                        {u.lastActiveAt ? new Date(u.lastActiveAt).toLocaleString() : '—'}
                      </div>
                    </div>
                  </div>

                  <div className="action-row">
                    <span className={`pill ${u.fcmTokensCount > 0 && u.notificationsEnabled !== false ? 'success' : 'warning'}`}>
                      {u.notificationsEnabled === false
                        ? 'Push Opted Out'
                        : u.fcmTokensCount > 0
                          ? `FCM Ready (${u.fcmTokensCount})`
                          : 'No FCM Token'}
                    </span>
                    <span className={`pill ${u.channelStatus === 'READY' || u.channelStatus === 'ACTIVE' || u.channelStatus === 'CONNECTED' ? 'success' : 'info'}`}>
                      Channel: {u.channelStatus || 'NOT_CREATED'}
                    </span>
                    <span className={`pill ${u.accountStatus === 'ACTIVE' ? 'success' : 'error'}`}>
                      {u.accountStatus}
                    </span>
                  </div>
                </div>

                {(u.favoriteGenres || []).length > 0 && (
                  <div className="interest-pill-list">
                    {u.favoriteGenres.slice(0, 6).map((g) => (
                      <span key={g} className="interest-pill">{g}</span>
                    ))}
                  </div>
                )}

                <div className="action-row" style={{ marginTop: 14 }}>
                  <button
                    type="button"
                    className="btn-primary small"
                    onClick={() => navigate(`/users/${encodeURIComponent(u.id)}`)}
                  >
                    View Details
                  </button>
                  <button
                    type="button"
                    className="btn-secondary small"
                    disabled={busy}
                    onClick={() => handleToggleStatus(u)}
                  >
                    {u.accountStatus === 'ACTIVE' ? 'Suspend' : 'Reactivate'}
                  </button>
                  <button
                    type="button"
                    className="btn-secondary small"
                    onClick={() => navigate(`/notifications?userId=${encodeURIComponent(u.id)}`)}
                  >
                    Send Alert
                  </button>
                  <button
                    type="button"
                    className="btn-danger small"
                    disabled={busy}
                    onClick={() => setDeleteTarget(u)}
                  >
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
        title="Delete User Account?"
        message={`Permanently delete "${deleteTarget?.displayName}" and their stored sync/delivery data?`}
        confirmLabel="Delete User"
        busy={Boolean(busyId)}
        onConfirm={confirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
