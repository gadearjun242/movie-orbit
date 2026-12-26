import React from 'react';

export default function EmptyState({ icon: Icon, title, description, actions }) {
  return (
    <div className="card empty-state">
      {Icon && (
        <div className="empty-state-icon">
          <Icon size={24} />
        </div>
      )}
      <h3>{title}</h3>
      {description && <p className="muted-copy">{description}</p>}
      {actions && <div className="empty-state-actions">{actions}</div>}
    </div>
  );
}
