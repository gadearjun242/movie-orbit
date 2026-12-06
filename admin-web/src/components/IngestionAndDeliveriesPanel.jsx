import React, { useState } from 'react';
import { adminApi } from '../api/client.js';

export default function IngestionAndDeliveriesPanel({ assets, movies, deliveries, mode, onRefresh }) {
  const [linkTarget, setLinkTarget] = useState({});
  const [feedback, setFeedback] = useState('');

  async function handleLinkAsset(asset) {
    const selectedMovieId = linkTarget[asset.publicId];
    const movie = movies.find((m) => m.publicId === selectedMovieId);
    if (!movie) return;
    setFeedback('');
    try {
      await adminApi.saveMovie({
        publicId: movie.publicId,
        title: movie.title,
        assetId: asset.publicId
      });
      setFeedback(`Linked ${asset.fileName} to ${movie.title}.`);
      await onRefresh();
    } catch (err) {
      setFeedback(`Link error: ${err.message}`);
    }
  }

  return (
    <div className="panel-stack">
      {feedback && <div className="card alert info">{feedback}</div>}

      {mode === 'ingestion' && (
        <section className="card">
          <h3>Telegram Source Channel Assets ({assets.length})</h3>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Movies posted into your private MovieOrbit Telegram source channel arrive via verified webhook and can be matched to TMDB metadata.
          </p>
          {assets.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 14 }}>
              No Telegram source channel posts ingested yet. Configure <code>TELEGRAM_BOT_TOKEN</code> and post a video file into <code>TELEGRAM_SOURCE_CHANNEL_ID</code>.
            </p>
          ) : (
            <div className="table-wrap" style={{ marginTop: 14 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>File</th>
                    <th>Size</th>
                    <th>Match Status</th>
                    <th>Link to Movie</th>
                  </tr>
                </thead>
                <tbody>
                  {assets.map((a) => (
                    <tr key={a.publicId}>
                      <td>
                        <strong>{a.fileName || a.publicId}</strong>
                        <div className="muted-copy">Msg #{a.sourceMessageId} · {a.mimeType}</div>
                      </td>
                      <td>{Math.round((a.fileSizeBytes || 0) / (1024 * 1024))} MB</td>
                      <td>
                        <span className={`pill ${a.matchStatus === 'LINKED' ? 'success' : 'warning'}`}>
                          {a.matchStatus}
                        </span>
                      </td>
                      <td>
                        <div className="action-row">
                          <select
                            value={linkTarget[a.publicId] ?? a.movieId ?? ''}
                            onChange={(e) => setLinkTarget({ ...linkTarget, [a.publicId]: e.target.value })}
                          >
                            <option value="">Select movie...</option>
                            {movies.map((m) => (
                              <option key={m.publicId} value={m.publicId}>
                                {m.title} ({m.releaseYear})
                              </option>
                            ))}
                          </select>
                          <button type="button" className="btn-primary small" onClick={() => handleLinkAsset(a)}>
                            Link
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      {mode === 'deliveries' && (
        <section className="card">
          <h3>Personal Channel Delivery Queue ({deliveries.length})</h3>
          <p className="muted-copy" style={{ marginTop: 6 }}>
            Tracks worker fan-out copying authorized source posts into opted-in users&apos; personal MovieOrbit Telegram channels.
          </p>
          {deliveries.length === 0 ? (
            <p className="muted-copy" style={{ marginTop: 14 }}>
              No channel deliveries queued yet. Click &ldquo;Queue Delivery&rdquo; on a published movie with a linked asset.
            </p>
          ) : (
            <div className="table-wrap" style={{ marginTop: 14 }}>
              <table className="data-table">
                <thead>
                  <tr>
                    <th>Movie ID</th>
                    <th>User ID</th>
                    <th>State</th>
                    <th>Attempts</th>
                    <th>Details</th>
                  </tr>
                </thead>
                <tbody>
                  {deliveries.map((d) => (
                    <tr key={`${d.userId}_${d.movieId}`}>
                      <td><code>{d.movieId}</code></td>
                      <td><code>{d.userId}</code></td>
                      <td>
                        <span className={`pill ${d.state === 'DELIVERED' ? 'success' : 'warning'}`}>
                          {d.state}
                        </span>
                      </td>
                      <td>{d.attempts ?? 0}</td>
                      <td className="muted-copy">{d.errorMessage || `Channel ${d.telegramChannelId}`}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}
