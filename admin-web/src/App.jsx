import React, { useCallback, useEffect, useState } from 'react';
import { adminApi, setAdminToken } from './api/client.js';
import AdminLoginPanel from './components/AdminLoginPanel.jsx';
import OverviewPanel from './components/OverviewPanel.jsx';
import MoviesCatalogPanel from './components/MoviesCatalogPanel.jsx';
import IngestionAndDeliveriesPanel from './components/IngestionAndDeliveriesPanel.jsx';
import AdsAndNotificationsPanel from './components/AdsAndNotificationsPanel.jsx';
import UsersAuditPanel from './components/UsersAuditPanel.jsx';

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview & Analytics' },
  { id: 'catalogue', label: 'Movies & TMDB' },
  { id: 'ingestion', label: 'Telegram Ingestion' },
  { id: 'deliveries', label: 'Channel Deliveries' },
  { id: 'ads', label: 'Ad Campaigns' },
  { id: 'notifications', label: 'Push Notifications' },
  { id: 'users', label: 'Users & Audit Logs' }
];

export default function App() {
  const [activeNav, setActiveNav] = useState('overview');
  const [readiness, setReadiness] = useState(null);
  const [authStatus, setAuthStatus] = useState({ claimRequired: false });
  const [adminUser, setAdminUser] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorBanner, setErrorBanner] = useState('');

  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');

  const [overview, setOverview] = useState(null);
  const [movies, setMovies] = useState([]);
  const [assets, setAssets] = useState([]);
  const [deliveries, setDeliveries] = useState([]);
  const [ads, setAds] = useState([]);
  const [users, setUsers] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);

  useEffect(() => {
    let cancelled = false;
    Promise.all([adminApi.fetchReadiness().catch(() => null), adminApi.getAuthStatus().catch(() => ({ claimRequired: false }))])
      .then(([ready, status]) => {
        if (cancelled) return;
        if (ready) setReadiness(ready);
        if (status) setAuthStatus(status);
        if (!ready) {
          setErrorBanner('Backend API is not reachable. Start Node.js API on port 3000.');
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const refreshAllData = useCallback(async () => {
    if (!adminUser) return;
    setLoading(true);
    setErrorBanner('');
    try {
      const [ov, mv, asRes, delRes, adRes, uRes, logRes] = await Promise.all([
        adminApi.getOverview(fromDate, toDate),
        adminApi.listMovies(),
        adminApi.listAssets(),
        adminApi.listDeliveries(),
        adminApi.listAds(),
        adminApi.listUsers(),
        adminApi.listAuditLogs()
      ]);
      setOverview(ov);
      setMovies(mv.movies || []);
      setAssets(asRes.assets || []);
      setDeliveries(delRes.deliveries || []);
      setAds(adRes.campaigns || []);
      setUsers(uRes.users || []);
      setAuditLogs(logRes.logs || []);
    } catch (err) {
      setErrorBanner(err.message || 'Failed to sync dashboard data.');
    } finally {
      setLoading(false);
    }
  }, [adminUser, fromDate, toDate]);

  useEffect(() => {
    if (adminUser) {
      refreshAllData();
    }
  }, [adminUser, refreshAllData]);

  function handleLogout() {
    setAdminToken('');
    setAdminUser(null);
    setOverview(null);
    setMovies([]);
    setAssets([]);
    setDeliveries([]);
    setAds([]);
    setUsers([]);
    setAuditLogs([]);
  }

  if (!adminUser) {
    return (
      <AdminLoginPanel
        claimRequired={authStatus.claimRequired}
        onAuthenticated={(admin) => setAdminUser(admin)}
      />
    );
  }

  return (
    <div className="admin-shell">
      <aside className="admin-sidebar">
        <div className="brand-lockup">
          <div className="brand-badge">M</div>
          <span>
            Movie<span className="brand-accent">Orbit</span> Admin
          </span>
        </div>

        <nav className="nav-group" aria-label="Admin Navigation">
          {NAV_ITEMS.map((item) => (
            <button
              key={item.id}
              type="button"
              className={`nav-item ${activeNav === item.id ? 'active' : ''}`}
              onClick={() => setActiveNav(item.id)}
            >
              {item.label}
            </button>
          ))}
        </nav>

        <div style={{ marginTop: 'auto', paddingTop: 16 }}>
          <button type="button" className="btn-secondary" style={{ width: '100%' }} onClick={handleLogout}>
            Sign Out ({adminUser.role})
          </button>
        </div>
      </aside>

      <main className="admin-main">
        <header className="topbar">
          <div>
            <h1>{NAV_ITEMS.find((i) => i.id === activeNav)?.label}</h1>
            <p className="muted-copy">
              MongoDB control plane · Telegram MTProto credentials remain server-side only
            </p>
          </div>
          <div className="action-row">
            {loading && <span className="pill warning">Syncing...</span>}
            {readiness ? (
              <span className={`pill ${readiness.status === 'ready' ? 'success' : 'warning'}`}>
                {readiness.status === 'ready' ? 'API Ready' : 'API Degraded'}
              </span>
            ) : (
              <span className="pill warning">API Offline</span>
            )}
          </div>
        </header>

        {errorBanner && (
          <div className="card alert error" role="alert">
            {errorBanner}
          </div>
        )}

        {activeNav === 'overview' && (
          <OverviewPanel
            overview={overview}
            readiness={readiness}
            fromDate={fromDate}
            toDate={toDate}
            onFromChange={setFromDate}
            onToChange={setToDate}
            onRefresh={refreshAllData}
            onNavigate={setActiveNav}
          />
        )}

        {activeNav === 'catalogue' && <MoviesCatalogPanel movies={movies} onRefresh={refreshAllData} />}

        {(activeNav === 'ingestion' || activeNav === 'deliveries') && (
          <IngestionAndDeliveriesPanel
            assets={assets}
            movies={movies}
            deliveries={deliveries}
            mode={activeNav}
            onRefresh={refreshAllData}
          />
        )}

        {(activeNav === 'ads' || activeNav === 'notifications') && (
          <AdsAndNotificationsPanel ads={ads} movies={movies} mode={activeNav} onRefresh={refreshAllData} />
        )}

        {activeNav === 'users' && (
          <UsersAuditPanel users={users} auditLogs={auditLogs} currentAdmin={adminUser} />
        )}
      </main>
    </div>
  );
}
