import React, { useMemo, useState } from 'react';
import { adminApi } from '../api/client.js';
import {
  IconCheck,
  IconHardDrive,
  IconLayers,
  IconLink,
  IconPlus,
  IconStar,
  IconTrash,
  IconUnlink
} from './Icons.jsx';
import QualityBadge, {
  QUALITY_PRESETS,
  formatBytes,
  formatDuration,
  inferQualityFromName,
  normalizeQuality,
  qualityRank
} from './QualityBadge.jsx';

export default function QualityManagerPanel({
  movieId,
  allAssets = [],
  pendingAssetIds = [],
  onPendingChange,
  onAssetsReload,
  showToast
}) {
  const isEditing = Boolean(movieId);

  const [mode, setMode] = useState('add'); // 'add' | 'link' | ''
  const [busyId, setBusyId] = useState('');
  const [editingQualityId, setEditingQualityId] = useState('');
  const [editingLabel, setEditingLabel] = useState('1080p');

  const [existingPickId, setExistingPickId] = useState('');
  const [existingPickQuality, setExistingPickQuality] = useState('1080p');
  const [newVariant, setNewVariant] = useState({
    fileName: '',
    sourceMessageId: '',
    qualityLabel: '1080p',
    fileSizeMb: '',
    durationSeconds: '',
    sourceChatId: '',
    codec: 'H.264',
    isDefault: false
  });

  const linkedAssets = useMemo(() => {
    const list = isEditing
      ? allAssets.filter((a) => a.movieId === movieId)
      : allAssets.filter((a) => pendingAssetIds.includes(a.publicId));
    return [...list].sort((a, b) => {
      if (Boolean(a.isDefault) !== Boolean(b.isDefault)) return a.isDefault ? -1 : 1;
      const rankDiff = qualityRank(b.qualityLabel) - qualityRank(a.qualityLabel);
      if (rankDiff !== 0) return rankDiff;
      return Number(b.fileSizeBytes || 0) - Number(a.fileSizeBytes || 0);
    });
  }, [allAssets, movieId, isEditing, pendingAssetIds]);

  const unlinkedAssets = useMemo(() => {
    return allAssets.filter((a) => {
      if (isEditing) return a.movieId !== movieId;
      return !pendingAssetIds.includes(a.publicId);
    });
  }, [allAssets, movieId, isEditing, pendingAssetIds]);

  async function handleSetDefault(asset) {
    if (!isEditing) return;
    setBusyId(asset.publicId);
    try {
      await adminApi.setDefaultAsset(asset.publicId);
      showToast(`${normalizeQuality(asset.qualityLabel)} set as default quality.`);
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Could not update default quality.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleSaveQualityEdit(asset) {
    setBusyId(asset.publicId);
    try {
      await adminApi.updateAsset(asset.publicId, { qualityLabel: editingLabel });
      showToast(`Updated quality label to ${normalizeQuality(editingLabel)}.`);
      setEditingQualityId('');
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Could not rename quality.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleUnlink(asset) {
    if (!isEditing) {
      onPendingChange?.(pendingAssetIds.filter((id) => id !== asset.publicId));
      return;
    }
    setBusyId(asset.publicId);
    try {
      await adminApi.unlinkMovieAsset(movieId, asset.publicId);
      showToast(`Unlinked ${normalizeQuality(asset.qualityLabel)} (${asset.fileName || asset.publicId}).`);
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Failed to unlink quality.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleDelete(asset) {
    setBusyId(asset.publicId);
    try {
      await adminApi.deleteAsset(asset.publicId);
      showToast(`Deleted "${asset.fileName || asset.publicId}".`);
      if (!isEditing) {
        onPendingChange?.(pendingAssetIds.filter((id) => id !== asset.publicId));
      }
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Failed to delete video asset.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleLinkExisting(e) {
    e.preventDefault();
    if (!existingPickId) {
      showToast('Pick a Telegram video from the list first.', 'error');
      return;
    }
    const target = allAssets.find((a) => a.publicId === existingPickId);
    if (!isEditing) {
      const nextIds = Array.from(new Set([...pendingAssetIds, existingPickId]));
      onPendingChange?.(nextIds);
      if (target && target.qualityLabel !== existingPickQuality) {
        await adminApi.updateAsset(existingPickId, { qualityLabel: existingPickQuality }).catch(() => {});
        await onAssetsReload();
      }
      setExistingPickId('');
      showToast(`Queued ${normalizeQuality(existingPickQuality)} video to attach on save.`);
      return;
    }

    setBusyId('link-existing');
    try {
      await adminApi.linkMovieAsset(movieId, {
        assetId: existingPickId,
        qualityLabel: existingPickQuality,
        isDefault: linkedAssets.length === 0
      });
      setExistingPickId('');
      showToast(`Linked ${normalizeQuality(existingPickQuality)} stream variant.`);
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Could not link Telegram asset.', 'error');
    } finally {
      setBusyId('');
    }
  }

  async function handleAddNewVariant(e) {
    e.preventDefault();
    const msgId = Number.parseInt(newVariant.sourceMessageId, 10);
    if (Number.isNaN(msgId) || msgId < 1 || !newVariant.fileName.trim()) {
      showToast('Enter both a file name and a valid Telegram message ID.', 'error');
      return;
    }
    const sizeBytes = Number(newVariant.fileSizeMb || 0) > 0
      ? Math.round(Number(newVariant.fileSizeMb) * 1024 * 1024)
      : 0;
    const durationSeconds = Number.parseInt(newVariant.durationSeconds || '0', 10) || 0;

    setBusyId('add-new');
    try {
      if (isEditing) {
        await adminApi.linkMovieAsset(movieId, {
          fileName: newVariant.fileName.trim(),
          sourceMessageId: msgId,
          ...(newVariant.sourceChatId.trim() ? { sourceChatId: newVariant.sourceChatId.trim() } : {}),
          qualityLabel: newVariant.qualityLabel,
          fileSizeBytes: sizeBytes,
          durationSeconds,
          codec: newVariant.codec.trim(),
          isDefault: newVariant.isDefault || linkedAssets.length === 0
        });
      } else {
        const res = await adminApi.registerAsset({
          fileName: newVariant.fileName.trim(),
          sourceMessageId: msgId,
          ...(newVariant.sourceChatId.trim() ? { sourceChatId: newVariant.sourceChatId.trim() } : {}),
          qualityLabel: newVariant.qualityLabel,
          fileSizeBytes: sizeBytes,
          durationSeconds,
          codec: newVariant.codec.trim()
        });
        if (res.asset?.publicId) {
          onPendingChange?.(Array.from(new Set([...pendingAssetIds, res.asset.publicId])));
        }
      }

      setNewVariant({
        fileName: '',
        sourceMessageId: '',
        qualityLabel: '720p',
        fileSizeMb: '',
        durationSeconds: '',
        sourceChatId: '',
        codec: 'H.264',
        isDefault: false
      });
      showToast(`Added ${normalizeQuality(newVariant.qualityLabel)} stream variant.`);
      await onAssetsReload();
    } catch (err) {
      showToast(err.message || 'Could not add video quality.', 'error');
    } finally {
      setBusyId('');
    }
  }

  return (
    <section className="card quality-studio">
      <div className="panel-heading-row">
        <div>
          <h3 className="panel-title">
            <IconLayers size={17} />
            <span>Multi-Quality Video Streams</span>
          </h3>
          <p className="muted-copy" style={{ marginTop: 4 }}>
            Attach 480p, 720p, 1080p, or 4K Telegram videos to this movie. Viewers can switch qualities live in the mobile player.
          </p>
        </div>
        <span className={`pill ${linkedAssets.length > 0 ? 'success' : 'warning'}`}>
          {linkedAssets.length} {linkedAssets.length === 1 ? 'variant' : 'variants'}
        </span>
      </div>

      {linkedAssets.length === 0 ? (
        <div className="quality-empty">
          <IconHardDrive size={20} />
          <span>No video streams attached yet. Add a Telegram video below so viewers can stream this title.</span>
        </div>
      ) : (
        <div className="quality-list">
          {linkedAssets.map((asset) => {
            const busy = busyId === asset.publicId;
            const isRenaming = editingQualityId === asset.publicId;
            return (
              <div key={asset.publicId} className={`quality-row ${asset.isDefault ? 'is-default' : ''}`}>
                <div className="quality-row-main">
                  <div className="quality-row-badges">
                    {isRenaming ? (
                      <div className="quality-inline-edit">
                        <select
                          value={editingLabel}
                          onChange={(e) => setEditingLabel(e.target.value)}
                          aria-label="Choose quality label"
                        >
                          {QUALITY_PRESETS.map((p) => (
                            <option key={p} value={p}>{p}</option>
                          ))}
                        </select>
                        <button
                          type="button"
                          className="btn-icon-sm success"
                          disabled={busy}
                          onClick={() => handleSaveQualityEdit(asset)}
                          title="Save quality"
                        >
                          <IconCheck size={13} />
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        className="quality-badge-btn"
                        title="Click to change quality label"
                        onClick={() => {
                          setEditingQualityId(asset.publicId);
                          setEditingLabel(normalizeQuality(asset.qualityLabel));
                        }}
                      >
                        <QualityBadge label={asset.qualityLabel} isDefault={asset.isDefault} />
                      </button>
                    )}
                    <span className="mono-chip">Msg #{asset.sourceMessageId}</span>
                    {asset.codec && <span className="mono-chip subtle">{asset.codec}</span>}
                  </div>
                  <div className="quality-filename" title={asset.fileName}>{asset.fileName || asset.publicId}</div>
                  <div className="quality-meta mono-num">
                    <span>{formatBytes(asset.fileSizeBytes)}</span>
                    <span>·</span>
                    <span>{formatDuration(asset.durationSeconds)}</span>
                    {asset.isDefault && <span className="default-label">Default stream</span>}
                  </div>
                </div>

                <div className="quality-row-actions">
                  {isEditing && !asset.isDefault && (
                    <button
                      type="button"
                      className="btn-secondary xsmall"
                      disabled={busy}
                      onClick={() => handleSetDefault(asset)}
                      title="Set as default playback quality"
                    >
                      <IconStar size={13} />
                      <span>Default</span>
                    </button>
                  )}
                  <button
                    type="button"
                    className="btn-icon-sm"
                    disabled={busy}
                    onClick={() => handleUnlink(asset)}
                    title="Unlink from this movie"
                    aria-label="Unlink video"
                  >
                    <IconUnlink size={14} />
                  </button>
                  <button
                    type="button"
                    className="btn-icon-sm danger"
                    disabled={busy}
                    onClick={() => handleDelete(asset)}
                    title="Delete asset permanently"
                    aria-label="Delete video asset"
                  >
                    <IconTrash size={14} />
                  </button>
                </div>
              </div>
            );
          })}
        </div>
      )}

      <div className="quality-tabs">
        <button
          type="button"
          className={`seg-tab ${mode === 'add' ? 'active' : ''}`}
          onClick={() => setMode(mode === 'add' ? '' : 'add')}
        >
          <IconPlus size={14} />
          <span>Add Telegram Quality</span>
        </button>
        <button
          type="button"
          className={`seg-tab ${mode === 'link' ? 'active' : ''}`}
          onClick={() => setMode(mode === 'link' ? '' : 'link')}
        >
          <IconLink size={14} />
          <span>Attach Existing ({unlinkedAssets.length})</span>
        </button>
      </div>

      {mode === 'add' && (
        <div className="quality-drawer">
          <div className="quality-preset-row">
            {QUALITY_PRESETS.map((preset) => (
              <button
                key={preset}
                type="button"
                className={`filter-chip ${newVariant.qualityLabel === preset ? 'active' : ''}`}
                onClick={() => setNewVariant((prev) => ({ ...prev, qualityLabel: preset }))}
              >
                {preset}
              </button>
            ))}
          </div>

          <div className="grid-2" style={{ marginTop: 12 }}>
            <label className="field">
              <span>Video File Name *</span>
              <input
                value={newVariant.fileName}
                onChange={(e) => {
                  const val = e.target.value;
                  setNewVariant((prev) => ({
                    ...prev,
                    fileName: val,
                    qualityLabel: /(2160p|4k|1440p|1080p|720p|480p|360p)/i.test(val)
                      ? inferQualityFromName(val)
                      : prev.qualityLabel
                  }));
                }}
                placeholder="Movie_Title_1080p.mp4"
              />
            </label>
            <label className="field">
              <span>Telegram Msg ID *</span>
              <input
                type="number"
                min="1"
                value={newVariant.sourceMessageId}
                onChange={(e) => setNewVariant((prev) => ({ ...prev, sourceMessageId: e.target.value }))}
                placeholder="e.g. 124"
              />
            </label>
          </div>

          <div className="grid-3" style={{ marginTop: 10 }}>
            <label className="field">
              <span>Size (MB)</span>
              <input
                type="number"
                min="0"
                value={newVariant.fileSizeMb}
                onChange={(e) => setNewVariant((prev) => ({ ...prev, fileSizeMb: e.target.value }))}
                placeholder="1450"
              />
            </label>
            <label className="field">
              <span>Duration (sec)</span>
              <input
                type="number"
                min="0"
                value={newVariant.durationSeconds}
                onChange={(e) => setNewVariant((prev) => ({ ...prev, durationSeconds: e.target.value }))}
                placeholder="7200"
              />
            </label>
            <label className="field">
              <span>Codec</span>
              <input
                value={newVariant.codec}
                onChange={(e) => setNewVariant((prev) => ({ ...prev, codec: e.target.value }))}
                placeholder="H.264 / HEVC"
              />
            </label>
          </div>

          <label className="field" style={{ marginTop: 10 }}>
            <span>Source Chat ID (blank = server default)</span>
            <input
              value={newVariant.sourceChatId}
              onChange={(e) => setNewVariant((prev) => ({ ...prev, sourceChatId: e.target.value }))}
              placeholder="-100..."
            />
          </label>

          <div className="action-row" style={{ marginTop: 12, justifyContent: 'space-between' }}>
            <label className="checkbox-field" style={{ margin: 0 }}>
              <input
                type="checkbox"
                checked={newVariant.isDefault}
                onChange={(e) => setNewVariant((prev) => ({ ...prev, isDefault: e.target.checked }))}
              />
              <span>Set as default quality</span>
            </label>
            <button
              type="button"
              className="btn-primary small"
              disabled={busyId === 'add-new'}
              onClick={handleAddNewVariant}
            >
              {busyId === 'add-new' ? 'Adding...' : `Add ${newVariant.qualityLabel} Variant`}
            </button>
          </div>
        </div>
      )}

      {mode === 'link' && (
        <div className="quality-drawer">
          <div className="grid-2">
            <label className="field">
              <span>Choose Existing Telegram Video</span>
              <select
                value={existingPickId}
                onChange={(e) => {
                  const id = e.target.value;
                  setExistingPickId(id);
                  const found = unlinkedAssets.find((a) => a.publicId === id);
                  if (found) {
                    setExistingPickQuality(normalizeQuality(found.qualityLabel || inferQualityFromName(found.fileName)));
                  }
                }}
              >
                <option value="">Select video asset...</option>
                {unlinkedAssets.map((a) => (
                  <option key={a.publicId} value={a.publicId}>
                    [{normalizeQuality(a.qualityLabel)}] {a.fileName || a.publicId} (Msg #{a.sourceMessageId})
                  </option>
                ))}
              </select>
            </label>
            <label className="field">
              <span>Assign Quality Label</span>
              <select
                value={existingPickQuality}
                onChange={(e) => setExistingPickQuality(e.target.value)}
              >
                {QUALITY_PRESETS.map((p) => (
                  <option key={p} value={p}>{p}</option>
                ))}
              </select>
            </label>
          </div>
          <div className="action-row" style={{ marginTop: 12, justifyContent: 'flex-end' }}>
            <button
              type="button"
              className="btn-primary small"
              disabled={busyId === 'link-existing' || !existingPickId}
              onClick={handleLinkExisting}
            >
              {busyId === 'link-existing' ? 'Linking...' : 'Attach Quality Variant'}
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
