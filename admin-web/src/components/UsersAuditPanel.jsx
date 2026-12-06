import React from 'react';

export default function UsersAuditPanel({ users, auditLogs, currentAdmin }) {
  return (
    <div className="panel-stack">
      <section className="card">
        <h3>Signed-In Administrator</h3>
        <p className="muted-copy" style={{ marginTop: 6 }}>
          {currentAdmin?.displayName} ({currentAdmin?.email}) · Role: <strong>{currentAdmin?.role}</strong>
        </p>
      </section>

      <div className="two-col">
        <section className="card">
          <h3>Registered Users ({users.length})</h3>
          {users.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>No Telegram users registered yet.</p>
          ) : (
            <div className="table-wrap" style={{ marginTop: 12 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>User</th>
                    <th>Status</th>
                    <th>Last Active</th>
                  </tr>
                </thead>
                <tbody>
                  {users.map((u) => (
                    <tr key={u.id}>
                      <td>
                        <strong>{u.displayName}</strong>
                        <div className="muted-copy">{u.username || u.id}</div>
                      </td>
                      <td>
                        <span className={`pill ${u.accountStatus === 'ACTIVE' ? 'success' : 'warning'}`}>
                          {u.accountStatus}
                        </span>
                      </td>
                      <td className="muted-copy">
                        {u.lastActiveAt ? new Date(u.lastActiveAt).toLocaleString() : '—'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section className="card">
          <h3>Admin Audit Logs ({auditLogs.length})</h3>
          {auditLogs.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 12 }}>No administrative actions logged yet.</p>
          ) : (
            <div className="table-wrap" style={{ marginTop: 12 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Action</th>
                    <th>Summary</th>
                    <th>Actor</th>
                  </tr>
                </thead>
                <tbody>
                  {auditLogs.map((log, idx) => (
                    <tr key={log._id || idx}>
                      <td><code>{log.action}</code></td>
                      <td>{log.summary}</td>
                      <td className="muted-copy">{log.adminEmail}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
