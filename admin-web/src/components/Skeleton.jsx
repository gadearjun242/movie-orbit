import React from 'react';

export function SkeletonBlock({ height = 16, width = '100%', radius = 8, style }) {
  return (
    <span
      className="skeleton-shimmer"
      style={{ display: 'block', height, width, borderRadius: radius, ...style }}
      aria-hidden="true"
    />
  );
}

export function KpiSkeletonGrid({ count = 6 }) {
  return (
    <div className="kpi-grid" aria-busy="true" aria-label="Loading metrics">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="card kpi-card">
          <SkeletonBlock height={11} width="52%" />
          <SkeletonBlock height={30} width="40%" style={{ marginTop: 12 }} />
          <SkeletonBlock height={11} width="68%" style={{ marginTop: 10 }} />
        </div>
      ))}
    </div>
  );
}

export function MovieCardSkeletonGrid({ count = 6 }) {
  return (
    <div className="movie-card-grid" aria-busy="true" aria-label="Loading movies">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className="card movie-admin-card">
          <div className="movie-admin-media">
            <SkeletonBlock height={122} width={82} radius={10} />
            <div style={{ flex: 1, display: 'grid', gap: 10 }}>
              <SkeletonBlock height={18} width="72%" />
              <SkeletonBlock height={12} width="48%" />
              <SkeletonBlock height={12} width="64%" />
              <div style={{ display: 'flex', gap: 6 }}>
                <SkeletonBlock height={22} width={52} radius={99} />
                <SkeletonBlock height={22} width={52} radius={99} />
              </div>
            </div>
          </div>
          <div style={{ display: 'flex', gap: 8, marginTop: 14 }}>
            <SkeletonBlock height={32} width={110} radius={8} />
            <SkeletonBlock height={32} width={84} radius={8} />
          </div>
        </div>
      ))}
    </div>
  );
}
