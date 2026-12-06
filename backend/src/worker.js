import { loadEnv } from './config/env.js';
import { connectMongo, disconnectMongo } from './db/mongo.js';
import { logError, logInfo } from './middleware/requestLogger.js';
import { createMongoStore } from './services/dataStore.js';
import { dispatchPersonalizedRecommendationNotifications } from './services/fcmService.js';
import { callTelegramBotApi } from './services/telegramBotService.js';
import { fetchTmdbMovieById } from './services/tmdbService.js';

export async function processQueuedDeliveries(env, store) {
  if (!env.telegramBotToken) return { processed: 0, skipped: 'BOT_NOT_CONFIGURED' };
  const queued = await store.listAllDeliveries({ state: 'QUEUED' });
  const now = Date.now();
  let processed = 0;

  for (const delivery of queued) {
    if (delivery.nextAttemptAt && new Date(delivery.nextAttemptAt).getTime() > now) continue;
    const movie = await store.findMovieById(delivery.movieId);
    const asset = await store.findAssetForMovie(delivery.movieId);
    if (!movie || !asset) continue;

    try {
      const copied = await callTelegramBotApi(
        'copyMessage',
        {
          chat_id: delivery.telegramChannelId,
          from_chat_id: asset.sourceChatId,
          message_id: asset.sourceMessageId,
          caption: `${movie.title} (${movie.releaseYear})`
        },
        env
      );
      await store.upsertDelivery({
        userId: delivery.userId,
        movieId: delivery.movieId,
        state: 'DELIVERED',
        deliveredMessageId: copied?.message_id || null,
        lastError: ''
      });
      processed += 1;
    } catch (err) {
      const backoffSec = err.retryAfterSeconds ? Number(err.retryAfterSeconds) + 2 : 60 * Math.max(1, (delivery.attempts || 0) + 1);
      await store.upsertDelivery({
        userId: delivery.userId,
        movieId: delivery.movieId,
        state: (delivery.attempts || 0) >= 4 ? 'FAILED' : 'QUEUED',
        attempts: (delivery.attempts || 0) + 1,
        nextAttemptAt: new Date(Date.now() + backoffSec * 1000),
        lastError: err.message
      });
    }
  }
  return { processed };
}

export async function refreshStaleTmdbMetadata(env, store) {
  if (!env.tmdbApiKey) return { refreshed: 0, skipped: 'TMDB_NOT_CONFIGURED' };
  const movies = await store.listMovies({ status: 'PUBLISHED' });
  const staleCutoff = Date.now() - 24 * 60 * 60 * 1000;
  let refreshed = 0;

  for (const m of movies) {
    if (m.adminApproved || !m.tmdbId) continue;
    const lastTs = m.metadataRefreshedAt ? new Date(m.metadataRefreshedAt).getTime() : 0;
    if (lastTs > staleCutoff) continue;
    try {
      const fresh = await fetchTmdbMovieById(m.tmdbId, env);
      await store.upsertMovie({ publicId: m.publicId, ...fresh });
      refreshed += 1;
    } catch (err) {
      logError('tmdb_refresh_failed', { movieId: m.publicId, errorMessage: err.message });
    }
  }
  return { refreshed };
}

async function startWorker() {
  const env = loadEnv();
  const connected = await connectMongo(env);
  const store = createMongoStore();

  logInfo('movieorbit_worker_ready', {
    mongoConfigured: Boolean(env.mongoUri),
    mongoConnected: connected,
    telegramMtprotoConfigured: Boolean(env.telegramApiId && env.telegramApiHash)
  });

  let lastRecDispatchAt = 0;
  const REC_INTERVAL_MS = 6 * 60 * 60 * 1000;

  const tick = async () => {
    if (!connected) return;
    try {
      await processQueuedDeliveries(env, store);
      await refreshStaleTmdbMetadata(env, store);
      if (Date.now() - lastRecDispatchAt >= REC_INTERVAL_MS) {
        lastRecDispatchAt = Date.now();
        await dispatchPersonalizedRecommendationNotifications({
          env,
          store,
          dryRun: false,
          cooldownDays: 7,
          includeContinueWatching: true
        });
      }
    } catch (err) {
      logError('worker_tick_error', { errorMessage: err.message });
    }
  };

  const interval = setInterval(tick, 30_000);

  const shutdown = async (signal) => {
    clearInterval(interval);
    logInfo('worker_shutdown', { signal });
    await disconnectMongo();
    process.exit(0);
  };

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

if (import.meta.url === `file://${process.argv[1]}`) {
  startWorker().catch((err) => {
    logError('worker_start_failed', { errorMessage: err.message });
    process.exit(1);
  });
}
