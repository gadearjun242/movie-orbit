import React, { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  IconAds,
  IconAudit,
  IconBell,
  IconDeliveries,
  IconMovies,
  IconOverview,
  IconPlus,
  IconSearch,
  IconTelegram,
  IconUsers,
  IconZap
} from './Icons.jsx';

const STATIC_ACTIONS = [
  { id: 'act-add-movie', label: 'Add New Movie', hint: 'Action', to: '/movies/new', icon: IconPlus },
  { id: 'act-overview', label: 'Overview & Analytics', hint: 'Page', to: '/overview', icon: IconOverview },
  { id: 'act-movies', label: 'Movies Catalogue', hint: 'Page', to: '/movies', icon: IconMovies },
  { id: 'act-ingestion', label: 'Telegram Channel Videos', hint: 'Page', to: '/ingestion', icon: IconTelegram },
  { id: 'act-deliveries', label: 'Delivery Queue', hint: 'Page', to: '/deliveries', icon: IconDeliveries },
  { id: 'act-notifications', label: 'Push Studio & Recommendations', hint: 'Page', to: '/notifications', icon: IconBell },
  { id: 'act-ads', label: 'Ad Campaigns', hint: 'Page', to: '/ads', icon: IconAds },
  { id: 'act-users', label: 'Users & Accounts', hint: 'Page', to: '/users', icon: IconUsers },
  { id: 'act-audit', label: 'Admin Audit Logs', hint: 'Page', to: '/audit', icon: IconAudit }
];

export default function CommandPalette({ open, onClose, movies = [] }) {
  const navigate = useNavigate();
  const inputRef = useRef(null);
  const [query, setQuery] = useState('');
  const [activeIndex, setActiveIndex] = useState(0);

  useEffect(() => {
    if (open) {
      setQuery('');
      setActiveIndex(0);
      setTimeout(() => inputRef.current?.focus(), 20);
    }
  }, [open]);

  const items = useMemo(() => {
    const q = query.trim().toLowerCase();
    const matchedStatic = STATIC_ACTIONS.filter(
      (a) => !q || a.label.toLowerCase().includes(q) || a.hint.toLowerCase().includes(q)
    );
    const matchedMovies = movies
      .filter((m) => !q || (m.title || '').toLowerCase().includes(q) || (m.genres || []).some((g) => g.toLowerCase().includes(q)))
      .slice(0, q ? 8 : 4)
      .map((m) => ({
        id: `mv-${m.publicId}`,
        label: m.title,
        hint: m.qualities?.length ? `${m.qualities.map((x) => x.qualityLabel).join(' · ')}` : m.status,
        to: `/movies/${m.publicId}`,
        icon: IconZap
      }));
    return [...matchedStatic, ...matchedMovies];
  }, [query, movies]);

  useEffect(() => {
    setActiveIndex(0);
  }, [query]);

  if (!open) return null;

  function selectItem(item) {
    if (!item) return;
    onClose();
    navigate(item.to);
  }

  function handleKeyDown(e) {
    if (e.key === 'Escape') {
      e.preventDefault();
      onClose();
    } else if (e.key === 'ArrowDown') {
      e.preventDefault();
      setActiveIndex((prev) => Math.min(items.length - 1, prev + 1));
    } else if (e.key === 'ArrowUp') {
      e.preventDefault();
      setActiveIndex((prev) => Math.max(0, prev - 1));
    } else if (e.key === 'Enter' && items[activeIndex]) {
      e.preventDefault();
      selectItem(items[activeIndex]);
    }
  }

  return (
    <div className="cmd-backdrop" role="dialog" aria-modal="true" aria-label="Command palette" onClick={onClose}>
      <div className="cmd-panel" onClick={(e) => e.stopPropagation()} onKeyDown={handleKeyDown}>
        <div className="cmd-search-row">
          <IconSearch size={17} />
          <input
            ref={inputRef}
            type="text"
            className="cmd-input"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Jump to page, action, or movie..."
          />
          <kbd className="cmd-kbd">ESC</kbd>
        </div>

        <div className="cmd-list" role="listbox">
          {items.length === 0 ? (
            <div className="cmd-empty">No matching commands or movies.</div>
          ) : (
            items.map((item, idx) => {
              const Icon = item.icon;
              return (
                <button
                  key={item.id}
                  type="button"
                  role="option"
                  aria-selected={idx === activeIndex}
                  className={`cmd-item ${idx === activeIndex ? 'active' : ''}`}
                  onMouseEnter={() => setActiveIndex(idx)}
                  onClick={() => selectItem(item)}
                >
                  <span className="cmd-item-left">
                    <Icon size={15} />
                    <span>{item.label}</span>
                  </span>
                  <span className="cmd-item-hint">{item.hint}</span>
                </button>
              );
            })
          )}
        </div>

        <div className="cmd-footer">
          <span>↑↓ Navigate</span>
          <span>↵ Open</span>
          <span>⌘K Toggle</span>
        </div>
      </div>
    </div>
  );
}
