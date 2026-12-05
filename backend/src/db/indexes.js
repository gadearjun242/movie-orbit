/**
 * Authoritative MongoDB index definitions for MovieOrbit collections.
 * Executed idempotently via `npm run migrate:indexes`.
 */
export const COLLECTION_INDEXES = {
  users: [
    { key: { publicId: 1 }, options: { unique: true, name: 'ux_users_public_id' } },
    { key: { telegramUserId: 1 }, options: { unique: true, name: 'ux_users_telegram_id' } },
    { key: { accountStatus: 1, updatedAt: -1 }, options: { name: 'ix_users_status_updated' } }
  ],
  user_devices: [
    { key: { userId: 1, deviceId: 1 }, options: { unique: true, name: 'ux_devices_user_device' } },
    { key: { fcmToken: 1 }, options: { sparse: true, name: 'ix_devices_fcm_token' } }
  ],
  telegram_connections: [
    { key: { userId: 1 }, options: { unique: true, name: 'ux_tg_conn_user' } }
  ],
  telegram_channels: [
    { key: { userId: 1 }, options: { unique: true, name: 'ux_tg_channels_user' } },
    { key: { telegramChannelId: 1 }, options: { unique: true, sparse: true, name: 'ux_tg_channels_tg_id' } }
  ],
  telegram_pairing_challenges: [
    { key: { nonceHash: 1 }, options: { unique: true, name: 'ux_tg_challenges_nonce' } },
    { key: { expiresAt: 1 }, options: { expireAfterSeconds: 0, name: 'ttl_tg_challenges_expiry' } }
  ],
  movies: [
    { key: { publicId: 1 }, options: { unique: true, name: 'ux_movies_public_id' } },
    { key: { status: 1, releaseDate: -1, popularity: -1 }, options: { name: 'ix_movies_catalog_sort' } },
    { key: { genres: 1, status: 1 }, options: { name: 'ix_movies_genres_status' } },
    { key: { tmdbId: 1 }, options: { unique: true, sparse: true, name: 'ux_movies_tmdb_id' } },
    { key: { title: 'text', originalTitle: 'text', synopsis: 'text' }, options: { name: 'tx_movies_search' } }
  ],
  movie_assets: [
    { key: { movieId: 1 }, options: { name: 'ix_assets_movie_id' } },
    { key: { fileUniqueId: 1 }, options: { unique: true, sparse: true, name: 'ux_assets_file_unique_id' } },
    { key: { sourceChatId: 1, sourceMessageId: 1 }, options: { unique: true, sparse: true, name: 'ux_assets_source_msg' } }
  ],
  user_movie_deliveries: [
    { key: { userId: 1, movieId: 1 }, options: { unique: true, name: 'ux_deliveries_user_movie' } },
    { key: { state: 1, nextAttemptAt: 1 }, options: { name: 'ix_deliveries_queue' } }
  ],
  favorites: [
    { key: { userId: 1, movieId: 1 }, options: { unique: true, name: 'ux_favorites_user_movie' } },
    { key: { userId: 1, createdAt: -1 }, options: { name: 'ix_favorites_user_recent' } }
  ],
  watch_progress: [
    { key: { userId: 1, movieId: 1 }, options: { unique: true, name: 'ux_progress_user_movie' } },
    { key: { userId: 1, updatedAt: -1 }, options: { name: 'ix_progress_user_updated' } }
  ],
  watch_sessions: [
    { key: { sessionId: 1 }, options: { unique: true, name: 'ux_sessions_id' } },
    { key: { movieId: 1, startedAt: -1 }, options: { name: 'ix_sessions_movie_time' } }
  ],
  user_preferences: [
    { key: { userId: 1 }, options: { unique: true, name: 'ux_prefs_user' } }
  ],
  notifications: [
    { key: { userId: 1, createdAt: -1 }, options: { name: 'ix_notifications_user_time' } }
  ],
  ad_campaigns: [
    { key: { status: 1, startAt: 1, endAt: 1, priority: -1 }, options: { name: 'ix_ads_active_schedule' } }
  ],
  ad_events: [
    { key: { idempotencyKey: 1 }, options: { unique: true, name: 'ux_ad_events_idempotency' } },
    { key: { campaignId: 1, eventType: 1, occurredAt: -1 }, options: { name: 'ix_ad_events_campaign_time' } }
  ],
  analytics_events: [
    { key: { eventId: 1 }, options: { unique: true, name: 'ux_analytics_event_id' } },
    { key: { movieId: 1, eventType: 1, occurredAt: -1 }, options: { name: 'ix_analytics_movie_time' } }
  ],
  admin_users: [
    { key: { email: 1 }, options: { unique: true, name: 'ux_admin_email' } }
  ],
  admin_audit_logs: [
    { key: { createdAt: -1 }, options: { name: 'ix_audit_created' } },
    { key: { adminId: 1, createdAt: -1 }, options: { name: 'ix_audit_admin_time' } }
  ]
};

export async function ensureMongoIndexes(db) {
  const results = [];
  for (const [collectionName, specs] of Object.entries(COLLECTION_INDEXES)) {
    const collection = db.collection(collectionName);
    for (const spec of specs) {
      const createdName = await collection.createIndex(spec.key, spec.options);
      results.push({ collection: collectionName, index: createdName });
    }
  }
  return results;
}
