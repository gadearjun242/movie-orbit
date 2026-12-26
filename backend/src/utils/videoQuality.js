/**
 * Shared video quality normalization, ranking, and summary helpers
 * for multi-quality movie assets (e.g., 360p, 480p, 720p, 1080p, 1440p, 4K).
 */

export const CANONICAL_QUALITIES = ['4K', '1440p', '1080p', '720p', '480p', '360p'];

export function normalizeQualityLabel(raw = '') {
  const value = String(raw || '').trim();
  if (!value) return '720p';
  const upper = value.toUpperCase();
  if (upper.includes('2160') || upper.includes('4K') || upper.includes('UHD')) return '4K';
  if (upper.includes('1440') || upper.includes('2K') || upper.includes('QHD')) return '1440p';
  if (upper.includes('1080') || upper === 'FHD' || upper.includes('FULL HD') || upper.includes('FULLHD')) return '1080p';
  if (upper.includes('720') || upper === 'HD') return '720p';
  if (upper.includes('480') || upper === 'SD') return '480p';
  if (upper.includes('360')) return '360p';
  return value.slice(0, 24);
}

export function inferQualityFromFileName(fileName = '') {
  const lower = String(fileName || '').toLowerCase();
  if (/(2160p|4k|uhd)/.test(lower)) return '4K';
  if (/(1440p|2k|qhd)/.test(lower)) return '1440p';
  if (/(1080p|fhd|fullhd|bluray)/.test(lower)) return '1080p';
  if (/(720p|\bhd\b)/.test(lower)) return '720p';
  if (/(480p|\bsd\b)/.test(lower)) return '480p';
  if (/360p/.test(lower)) return '360p';
  return 'HD';
}

export function qualityRank(label = '') {
  const norm = normalizeQualityLabel(label).toUpperCase();
  if (norm === '4K') return 6;
  if (norm === '1440P') return 5;
  if (norm === '1080P') return 4;
  if (norm === '720P') return 3;
  if (norm === '480P') return 2;
  if (norm === '360P') return 1;
  return 0;
}

export function sortAssetsByQuality(assets = []) {
  return [...assets].sort((a, b) => {
    const defA = a.isDefault ? 1 : 0;
    const defB = b.isDefault ? 1 : 0;
    if (defA !== defB) return defB - defA;
    const rankDiff = qualityRank(b.qualityLabel) - qualityRank(a.qualityLabel);
    if (rankDiff !== 0) return rankDiff;
    const sizeDiff = Number(b.fileSizeBytes || 0) - Number(a.fileSizeBytes || 0);
    if (sizeDiff !== 0) return sizeDiff;
    return Number(b.sourceMessageId || 0) - Number(a.sourceMessageId || 0);
  });
}

export function pickPreferredAsset(assets = [], { assetId = '', quality = '' } = {}) {
  const list = sortAssetsByQuality(assets);
  if (list.length === 0) return null;

  if (assetId) {
    const exact = list.find((a) => a.publicId === assetId);
    if (exact) return exact;
  }

  if (quality) {
    const target = normalizeQualityLabel(quality).toLowerCase();
    const byNorm = list.find((a) => normalizeQualityLabel(a.qualityLabel).toLowerCase() === target);
    if (byNorm) return byNorm;
    const byRaw = list.find((a) => String(a.qualityLabel || '').trim().toLowerCase() === String(quality).trim().toLowerCase());
    if (byRaw) return byRaw;
  }

  return list.find((a) => a.isDefault) || list[0];
}

export function mapAssetQualitySummary(asset, userDelivery = null) {
  const variants = Array.isArray(userDelivery?.deliveredVariants) ? userDelivery.deliveredVariants : [];
  const variantMatch = variants.find((v) => v.assetId === asset.publicId);
  const legacyMatch =
    userDelivery &&
    userDelivery.state === 'DELIVERED' &&
    userDelivery.assetId === asset.publicId &&
    Number(userDelivery.deliveredMessageId || 0) > 0;

  return {
    assetId: asset.publicId,
    qualityLabel: normalizeQualityLabel(asset.qualityLabel || inferQualityFromFileName(asset.fileName)),
    rawQualityLabel: asset.qualityLabel || 'HD',
    fileName: asset.fileName || '',
    mimeType: asset.mimeType || 'video/mp4',
    fileSizeBytes: Number(asset.fileSizeBytes || 0),
    durationSeconds: Number(asset.durationSeconds || 0),
    codec: asset.codec || '',
    sourceMessageId: Number(asset.sourceMessageId || 0),
    isDefault: Boolean(asset.isDefault),
    telegramChannelId: variantMatch?.telegramChannelId || (legacyMatch ? userDelivery.telegramChannelId : null) || null,
    deliveredMessageId: Number(variantMatch?.deliveredMessageId || (legacyMatch ? userDelivery.deliveredMessageId : 0) || 0) || null
  };
}
