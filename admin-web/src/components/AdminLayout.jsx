import React, { useCallback, useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';
import {
  IconAds,
  IconAudit,
  IconBell,
  IconDeliveries,
  IconMenu,
  IconMore,
  IconMovies,
  IconOverview,
  IconTelegram,
  IconUsers
} from './Icons.jsx';

const ROUTE_TITLES = [
  { prefix: '/overview', title: 'Overview & Analytics' },
  { prefix: '/movies/new', title: 'Add Movie' },
  { prefix: '/movies/', title: 'Edit Movie' },
  { prefix: '/movies', title: 'Movies Catalogue' },
  { prefix: '/ingestion', title: 'Telegram Channel Videos' },
  { prefix: '/deliveries', title: 'Delivery Queue' },
  { prefix: '/ads', title: 'Ad Campaigns' },
  { prefix: '/notifications', title: 'Notifications & Recommendations' },
  { prefix: '/users/', title: 'User Details' },
  { prefix: '/users', title: 'Users & Accounts' },
  { prefix: '/audit', title: 'Admin Audit Logs' }
];

export default function AdminLayout() {
  const { adminUser, readiness, connectionError, logout, refreshSystemStatus } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [badges, setBadges] = useState({ unmatchedAssets: 0, drafts: 0, failedDeliveries: 0, queuedDeliveries: 0 });
  const [toast, setToast] = useState(null);
  const location = useLocation();
  const navigate = useNavigate();

  const loadBadges = useCallback(async () => {
    try {
      const ov = await adminApi.getOverview().catch(() => null);
      setBadges({
        unmatchedAssets: ov?.kpis?.unmatchedAssets ?? 0,
        drafts: ov?.kpis?.draftMovies ?? 0,
        failedDeliveries: ov?.kpis?.failedDeliveries ?? 0,
        queuedDeliveries: ov?.kpis?.queuedDeliveries ?? 0
      });
    } catch {
      // Non-blocking badge refresh
    }
  }, []);

  useEffect(() => {
    loadBadges();
  }, [loadBadges]);

  useEffect(() => {
    setDrawerOpen(false);
  }, [location.pathname]);

  const showToast = useCallback((message, tone = 'info') => {
    setToast({ message, tone, id: Date.now() });
  }, []);

  useEffect(() => {
    if (!toast) return undefined;
    const t = setTimeout(() => setToast(null), 4200);
    return () => clearTimeout(t);
  }, [toast]);

  const pageTitle =
    ROUTE_TITLES.find((r) => location.pathname.startsWith(r.prefix))?.title || 'MovieOrbit Admin';

  const navLinks = [
    { to: '/overview', label: 'Overview', icon: IconOverview },
    { to: '/movies', label: 'Movies', icon: IconMovies, badge: badges.drafts || 0 },
    { to: '/ingestion', label: 'Telegram Videos', icon: IconTelegram, badge: badges.unmatchedAssets || 0 },
    {
      to: '/deliveries',
      label: 'Deliveries',
      icon: IconDeliveries,
      badge: badges.failedDeliveries || badges.queuedDeliveries || 0,
      warn: badges.failedDeliveries > 0
    },
    { to: '/ads', label: 'Ad Campaigns', icon: IconAds },
    { to: '/notifications', label: 'Notifications', icon: IconBell },
    { to: '/users', label: 'Users', icon: IconUsers },
    { to: '/audit', label: 'Audit Logs', icon: IconAudit }
  ];

  function handleSignOut() {
    logout();
    navigate('/login', { replace: true });
  }

  return (
    <div className="admin-shell">
      {drawerOpen && (
        <div
          className="drawer-scrim"
          aria-hidden="true"
          onClick={() => setDrawerOpen(false)}
        />
      )}

      <aside className={`admin-sidebar ${drawerOpen ? 'drawer-open' : ''}`} aria-label="Admin Navigation">
        <div className="sidebar-header">
          <div className="brand-lockup">
            <div className="brand-badge">M</div>
            <span>
              Movie<span className="brand-accent">Orbit</span> Admin
            </span>
          </div>
          <button
            type="button"
            className="btn-icon mobile-only"
            aria-label="Close navigation menu"
            onClick={() => setDrawerOpen(false)}
          >
            ✕
          </button>
        </div>

        <nav className="nav-group">
          {navLinks.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
              >
                <span className="nav-item-main">
                  <Icon size={17} />
                  <span>{item.label}</span>
                </span>
                {item.badge > 0 && (
                  <span className={`nav-badge ${item.warn ? 'warn' : ''}`}>{item.badge}</span>
                )}
              </NavLink>
            );
          })}
        </nav>

        <div className="sidebar-footer">
          <div className="admin-profile-chip">
            <strong>{adminUser?.displayName || 'Administrator'}</strong>
            <span className="muted-copy">{adminUser?.email}</span>
            <span className="pill success" style={{ alignSelf: 'flex-start', marginTop: 6 }}>
              {adminUser?.role || 'SUPER_ADMIN'}
            </span>
          </div>
          <button type="button" className="btn-secondary" style={{ width: '100%' }} onClick={handleSignOut}>
            Sign Out
          </button>
        </div>
      </aside>

      <div className="admin-content-wrap">
        <header className="mobile-appbar">
          <button
            type="button"
            className="btn-icon"
            aria-label="Open menu"
            onClick={() => setDrawerOpen(true)}
          >
            <IconMenu size={20} />
          </button>
          <span className="mobile-appbar-title">{pageTitle}</span>
          <span className={`pill ${readiness?.status === 'ready' ? 'success' : 'warning'}`}>
            {readiness?.status === 'ready' ? 'Live' : 'Check'}
          </span>
        </header>

        <main className="admin-main">
          <header className="topbar desktop-topbar">
            <div>
              <h1>{pageTitle}</h1>
              <p className="muted-copy">
                Connected to {adminApi.apiRoot}
              </p>
            </div>
            <div className="action-row">
              <button type="button" className="btn-secondary small" onClick={() => navigate('/notifications')}>
                Push Studio
              </button>
              <button type="button" className="btn-secondary small" onClick={() => { refreshSystemStatus(); loadBadges(); }}>
                Check API
              </button>
              {readiness ? (
                <span className={`pill ${readiness.status === 'ready' ? 'success' : 'warning'}`}>
                  {readiness.status === 'ready' ? 'API Ready' : 'API Degraded'}
                </span>
              ) : (
                <span className="pill warning">API Offline</span>
              )}
            </div>
          </header>

          {connectionError && (
            <div className="card alert error" role="alert">
              {connectionError}
            </div>
          )}

          {toast && (
            <div className={`card alert ${toast.tone === 'error' ? 'error' : 'info'}`} role="status">
              {toast.message}
            </div>
          )}

          <Outlet context={{ refreshBadges: loadBadges, showToast }} />
        </main>
      </div>

      <nav className="mobile-bottom-nav" aria-label="Mobile Quick Navigation">
        <NavLink to="/overview" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconOverview size={19} />
          <span>Overview</span>
        </NavLink>
        <NavLink to="/movies" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconMovies size={19} />
          <span>Movies</span>
        </NavLink>
        <NavLink to="/ingestion" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconTelegram size={19} />
          <span>Telegram</span>
        </NavLink>
        <NavLink to="/users" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconUsers size={19} />
          <span>Users</span>
        </NavLink>
        <button
          type="button"
          className={`bottom-nav-item ${drawerOpen ? 'active' : ''}`}
          onClick={() => setDrawerOpen(true)}
        >
          <IconMore size={19} />
          <span>More</span>
        </button>
      </nav>
    </div>
  );
}
