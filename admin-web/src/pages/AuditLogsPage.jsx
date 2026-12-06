import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { adminApi } from '../api/client.js';

export default function AuditLogsPage() {
  const { showToast } = useOutletContext();
  const [logs, setLogs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState('');

  const loadLogs = useCallback(async () => {
    setLoading(true);
    try {
      const res = await adminApi.listAuditLogs();
      setLogs(res.logs || []);
    } catch (err) {
      showToast(err.message || 'Failed to load audit logs.', 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadLogs();
  }, [loadLogs]);

  const filteredLogs = useMemo(() => {
    const q = query.trim().toLowerCase();
    if (!q) return logs;
    return logs.filter(
      (log) =>
        (log.action || '').toLowerCase().includes(q) ||
        (log.summary || '').toLowerCase().includes(q) ||
        (log.adminEmail || '').toLowerCase().includes(q)
    );
  }, [logs, query]);

  return (
    <div className="panel-stack">
      <div className="card filter-bar">
        <div className="inline-form" style={{ flex: '1 1 260px' }}>
          <input
            type="search"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Filter logs by action, summary, or admin email..."
          />
        </div>
        <button type="button" className="btn-secondary" onClick={loadLogs} disabled={loading}>
          Refresh
        </button>
      </div>

      <section className="card">
        <h3>Administrative Activity ({filteredLogs.length})</h3>
        {loading ? (
          <p className="muted-copy" style={{ marginTop: 12 }}>Loading audit trail...</p>
        ) : filteredLogs.length === 0 ? (
          <p className="muted-copy" style={{ marginTop: 12 }}>No matching audit records found.</p>
        ) : (
          <div className="table-wrap" style={{ marginTop: 12 }}>
            <table className="data-table">
              <thead>
                <tr>
                  <th>Action</th>
                  <th>Summary</th>
                  <th>Actor</th>
                  <th>Timestamp</th>
                </tr>
              </thead>
              <tbody>
                {filteredLogs.map((log, idx) => (
                  <tr key={log._id || `${log.action}_${idx}`}>
                    <td><code>{log.action}</code></td>
                    <td>{log.summary}</td>
                    <td className="muted-copy">{log.adminEmail || 'system'}</td>
                    <td className="muted-copy">
                      {log.createdAt ? new Date(log.createdAt).toLocaleString() : '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
