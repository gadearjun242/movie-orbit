import React, { useCallback, useEffect, useState } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { adminApi } from '../api/client.js';
import { useAuth } from '../context/AuthContext.jsx';
import CommandPalette from './CommandPalette.jsx';
import ToastStack from './ToastStack.jsx';
import {
  IconAds,
  IconAudit,
  IconBell,
  IconCommand,
  IconDeliveries,
  IconLogOut,
  IconMenu,
  IconMore,
  IconMovies,
  IconOverview,
  IconPlus,
  IconSearch,
  IconTelegram,
  IconUsers,
  IconX
} from './Icons.jsx';

const ROUTE_META = [
  { prefix: '/overview', title: 'Overview', subtitle: 'Catalogue health, multi-quality coverage & live metrics' },
  { prefix: '/movies/new', title: 'Add Movie', subtitle: 'Create a title and attach 480p–4K Telegram video streams' },
  { prefix: '/movies/', title: 'Movie Studio', subtitle: 'Edit metadata, artwork & manage multiple video qualities' },
  { prefix: '/movies', title: 'Movies Catalogue', subtitle: 'Manage published titles, featured picks & quality tracks' },
  { prefix: '/ingestion', title: 'Telegram Videos', subtitle: 'Sync channel posts and attach multiple qualities per movie' },
  { prefix: '/deliveries', title: 'Delivery Queue', subtitle: 'Monitor personal Telegram channel copy jobs' },
  { prefix: '/ads', title: 'Ad Campaigns', subtitle: 'Manage banner and pre-roll video sponsorships' },
  { prefix: '/notifications', title: 'Push Studio', subtitle: 'Send alerts and personalized movie recommendations' },
  { prefix: '/users/', title: 'User Details', subtitle: 'Inspect connected channel, watch activity & account status' },
  { prefix: '/users', title: 'Users & Accounts', subtitle: 'Manage registered viewers and Telegram connections' },
  { prefix: '/audit', title: 'Audit Logs', subtitle: 'Immutable record of administrator changes' }
];

export default function AdminLayout() {
  const { adminUser, readiness, connectionError, logout, refreshSystemStatus } = useAuth();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [cmdOpen, setCmdOpen] = useState(false);
  const [cmdMovies, setCmdMovies] = useState([]);
  const [badges, setBadges] = useState({ unmatchedAssets: 0, drafts: 0, failedDeliveries: 0, queuedDeliveries: 0 });
  const [toasts, setToasts] = useState([]);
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

  // Global Cmd/Ctrl+K shortcut for Command Palette
  useEffect(() => {
    function onKeyDown(e) {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setCmdOpen((prev) => !prev);
      }
    }
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  // Load lightweight movies list when Command Palette opens
  useEffect(() => {
    if (!cmdOpen) return;
    adminApi.listMovies()
      .then((res) => setCmdMovies(res.movies || []))
      .catch(() => {});
  }, [cmdOpen]);

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const showToast = useCallback((message, tone = 'info') => {
    const id = `${Date.now()}_${Math.random().toString(36).slice(2, 6)}`;
    setToasts((prev) => [...prev.slice(-3), { id, message, tone }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4200);
  }, []);

  const routeMeta =
    ROUTE_META.find((r) => location.pathname.startsWith(r.prefix)) || {
      title: 'MovieOrbit Studio',
      subtitle: adminApi.apiRoot
    };

  const navSections = [
    {
      label: 'Content',
      items: [
        { to: '/overview', label: 'Overview', icon: IconOverview },
        { to: '/movies', label: 'Movies', icon: IconMovies, badge: badges.drafts || 0 },
        { to: '/ingestion', label: 'Telegram Videos', icon: IconTelegram, badge: badges.unmatchedAssets || 0 },
        {
          to: '/deliveries',
          label: 'Deliveries',
          icon: IconDeliveries,
          badge: badges.failedDeliveries || badges.queuedDeliveries || 0,
          warn: badges.failedDeliveries > 0
        }
      ]
    },
    {
      label: 'Growth & Audience',
      items: [
        { to: '/notifications', label: 'Push Studio', icon: IconBell },
        { to: '/ads', label: 'Ad Campaigns', icon: IconAds },
        { to: '/users', label: 'Users', icon: IconUsers }
      ]
    },
    {
      label: 'System',
      items: [{ to: '/audit', label: 'Audit Logs', icon: IconAudit }]
    }
  ];

  const isReady = readiness?.status === 'ready';

  function handleSignOut() {
    logout();
    navigate('/login', { replace: true });
  }

  const initial = (adminUser?.displayName || adminUser?.email || 'A').charAt(0).toUpperCase();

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
          <div className="brand-lockup" onClick={() => navigate('/overview')} style={{ cursor: 'pointer' }}>
            <div className="brand-badge">M</div>
            <div className="brand-text">
              <span className="brand-name">
                Movie<span className="brand-accent">Orbit</span>
              </span>
              <span className="brand-sub">Studio Console</span>
            </div>
          </div>
          <button
            type="button"
            className="btn-icon mobile-only"
            aria-label="Close navigation menu"
            onClick={() => setDrawerOpen(false)}
          >
            <IconX size={18} />
          </button>
        </div>

        <button
          type="button"
          className="sidebar-cmd-btn"
          onClick={() => setCmdOpen(true)}
        >
          <span className="sidebar-cmd-left">
            <IconSearch size={14} />
            <span>Quick jump...</span>
          </span>
          <kbd className="cmd-kbd">
            <IconCommand size={10} />K
          </kbd>
        </button>

        <nav className="nav-sections">
          {navSections.map((section) => (
            <div key={section.label} className="nav-section">
              <div className="nav-section-label">{section.label}</div>
              <div className="nav-group">
                {section.items.map((item) => {
                  const Icon = item.icon;
                  return (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      className={({ isActive }) => `nav-item ${isActive ? 'active' : ''}`}
                    >
                      <span className="nav-item-main">
                        <Icon size={16} />
                        <span>{item.label}</span>
                      </span>
                      {item.badge > 0 && (
                        <span className={`nav-badge ${item.warn ? 'warn' : ''}`}>{item.badge}</span>
                      )}
                    </NavLink>
                  );
                })}
              </div>
            </div>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="sidebar-status-row">
            <span className={`status-dot ${isReady ? 'ok' : 'warn'}`} />
            <span className="muted-copy" style={{ fontSize: '0.76rem' }}>
              {isReady ? 'Backend Live' : 'Checking API'}
            </span>
            <button
              type="button"
              className="link-btn"
              onClick={() => { refreshSystemStatus(); loadBadges(); }}
            >
              Sync
            </button>
          </div>
          <div className="admin-profile-chip">
            <div className="avatar-circle">{initial}</div>
            <div className="admin-profile-meta">
              <strong>{adminUser?.displayName || 'Admin'}</strong>
              <span className="muted-copy">{adminUser?.email}</span>
            </div>
          </div>
          <button type="button" className="btn-secondary small" style={{ width: '100%' }} onClick={handleSignOut}>
            <IconLogOut size={14} />
            <span>Sign Out</span>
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
          <span className="mobile-appbar-title">{routeMeta.title}</span>
          <button
            type="button"
            className="btn-icon"
            aria-label="Quick search"
            onClick={() => setCmdOpen(true)}
          >
            <IconSearch size={18} />
          </button>
        </header>

        <header className="desktop-topbar">
          <div className="desktop-topbar-title">
            <h1>{routeMeta.title}</h1>
            <p className="muted-copy">{routeMeta.subtitle}</p>
          </div>
          <div className="action-row">
            <button
              type="button"
              className="btn-secondary small"
              onClick={() => setCmdOpen(true)}
            >
              <IconSearch size={14} />
              <span>Search</span>
              <kbd className="cmd-kbd inline">⌘K</kbd>
            </button>
            <button
              type="button"
              className="btn-primary small"
              onClick={() => navigate('/movies/new')}
            >
              <IconPlus size={14} />
              <span>Add Movie</span>
            </button>
          </div>
        </header>

        <main className="admin-main">
          {connectionError && (
            <div className="card alert error" role="alert">
              {connectionError}
            </div>
          )}

          <Outlet context={{ refreshBadges: loadBadges, showToast }} />
        </main>
      </div>

      <nav className="mobile-bottom-nav" aria-label="Mobile Quick Navigation">
        <NavLink to="/overview" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconOverview size={18} />
          <span>Overview</span>
        </NavLink>
        <NavLink to="/movies" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconMovies size={18} />
          <span>Movies</span>
        </NavLink>
        <NavLink to="/ingestion" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconTelegram size={18} />
          <span>Videos</span>
        </NavLink>
        <NavLink to="/users" className={({ isActive }) => `bottom-nav-item ${isActive ? 'active' : ''}`}>
          <IconUsers size={18} />
          <span>Users</span>
        </NavLink>
        <button
          type="button"
          className={`bottom-nav-item ${drawerOpen ? 'active' : ''}`}
          onClick={() => setDrawerOpen(true)}
        >
          <IconMore size={18} />
          <span>More</span>
        </button>
      </nav>

      <CommandPalette open={cmdOpen} onClose={() => setCmdOpen(false)} movies={cmdMovies} />
      <ToastStack toasts={toasts} onDismiss={dismissToast} />
    </div>
  );
}
