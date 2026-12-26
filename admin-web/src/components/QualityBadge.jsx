import React from 'react';

export const QUALITY_PRESETS = ['4K', '1440p', '1080p', '720p', '480p', '360p'];

export function normalizeQuality(raw = '') {
  const value = String(raw || '').trim();
  if (!value) return '720p';
  const upper = value.toUpperCase();
  if (upper.includes('2160') || upper.includes('4K') || upper.includes('UHD')) return '4K';
  if (upper.includes('1440') || upper.includes('2K') || upper.includes('QHD')) return '1440p';
  if (upper.includes('1080') || upper === 'FHD' || upper.includes('FULL HD')) return '1080p';
  if (upper.includes('720') || upper === 'HD') return '720p';
  if (upper.includes('480') || upper === 'SD') return '480p';
  if (upper.includes('360')) return '360p';
  return value.slice(0, 20);
}

export function qualityRank(label = '') {
  const norm = normalizeQuality(label).toUpperCase();
  if (norm === '4K') return 6;
  if (norm === '1440P') return 5;
  if (norm === '1080P') return 4;
  if (norm === '720P') return 3;
  if (norm === '480P') return 2;
  if (norm === '360P') return 1;
  return 0;
}

export function formatBytes(bytes = 0) {
  const num = Number(bytes || 0);
  if (!num || num <= 0) return '—';
  if (num >= 1024 ** 3) return `${(num / 1024 ** 3).toFixed(2)} GB`;
  if (num >= 1024 ** 2) return `${Math.round(num / 1024 ** 2)} MB`;
  return `${Math.round(num / 1024)} KB`;
}

export function formatDuration(seconds = 0) {
  const total = Number(seconds || 0);
  if (!total || total <= 0) return '—';
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  if (h > 0) return `${h}h ${m}m`;
  return `${m}m`;
}

export function inferQualityFromName(fileName = '') {
  const lower = String(fileName || '').toLowerCase();
  if (/(2160p|4k|uhd)/.test(lower)) return '4K';
  if (/(1440p|2k|qhd)/.test(lower)) return '1440p';
  if (/(1080p|fhd|bluray)/.test(lower)) return '1080p';
  if (/(720p|\bhd\b)/.test(lower)) return '720p';
  if (/(480p|\bsd\b)/.test(lower)) return '480p';
  if (/360p/.test(lower)) return '360p';
  return '1080p';
}

export default function QualityBadge({ label, isDefault = false, compact = false }) {
  const normalized = normalizeQuality(label);
  const upper = normalized.toUpperCase();
  let tier = 'sd';
  if (upper === '4K') tier = 'uhd';
  else if (upper === '1440P' || upper === '1080P') tier = 'fhd';
  else if (upper === '720P') tier = 'hd';

  return (
    <span
      className={`quality-badge ${tier} ${compact ? 'compact' : ''}`}
      title={isDefault ? `${normalized} (Default stream quality)` : normalized}
    >
      {normalized}
      {isDefault && <span className="quality-default-dot" aria-label="Default">★</span>}
    </span>
  );
}
