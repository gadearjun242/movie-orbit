import { loadEnv } from './config/env.js';
import { connectMongo, disconnectMongo } from './db/mongo.js';
import { logError, logInfo } from './middleware/requestLogger.js';

async function startWorker() {
  const env = loadEnv();
  await connectMongo(env);

  logInfo('movieorbit_worker_ready', {
    mongoConfigured: Boolean(env.mongoUri),
    redisConfigured: Boolean(env.redisUrl),
    telegramMtprotoConfigured: Boolean(env.telegramApiId && env.telegramApiHash)
  });

  const heartbeat = setInterval(() => {
    logInfo('worker_heartbeat', { status: 'idle' });
  }, 60_000);

  const shutdown = async (signal) => {
    clearInterval(heartbeat);
    logInfo('worker_shutdown', { signal });
    await disconnectMongo();
    process.exit(0);
  };

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

startWorker().catch((err) => {
  logError('worker_start_failed', { errorMessage: err.message });
  process.exit(1);
});
