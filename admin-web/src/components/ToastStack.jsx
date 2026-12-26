import React from 'react';
import { IconCheck, IconX } from './Icons.jsx';

export default function ToastStack({ toasts = [], onDismiss }) {
  if (!toasts.length) return null;
  return (
    <div className="toast-stack" role="region" aria-live="polite" aria-label="Notifications">
      {toasts.map((t) => (
        <div key={t.id} className={`toast-item ${t.tone || 'info'}`} role="status">
          <span className="toast-icon">
            {t.tone === 'error' ? <IconX size={14} /> : <IconCheck size={14} />}
          </span>
          <span className="toast-message">{t.message}</span>
          <button
            type="button"
            className="toast-close"
            aria-label="Dismiss notification"
            onClick={() => onDismiss(t.id)}
          >
            <IconX size={13} />
          </button>
        </div>
      ))}
    </div>
  );
}
