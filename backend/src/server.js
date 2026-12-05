import { createApp } from './app.js';
import { loadEnv } from './config/env.js';
import { connectMongo, disconnectMongo } from './db/mongo.js';
import { logError, logInfo } from './middleware/requestLogger.js';

async function bootstrap() {
  const env = loadEnv();
  await connectMongo(env);

  const app = createApp(env);
  const server = app.listen(env.port, () => {
    logInfo('movieorbit_backend_listening', {
      port: env.port,
      nodeEnv: env.nodeEnv,
      apiBaseUrl: env.apiBaseUrl
    });
  });

  const shutdown = async (signal) => {
    logInfo('shutdown_initiated', { signal });
    server.close(async () => {
      await disconnectMongo();
      process.exit(0);
    });
  };

  process.on('SIGINT', () => shutdown('SIGINT'));
  process.on('SIGTERM', () => shutdown('SIGTERM'));
}

bootstrap().catch((err) => {
  logError('backend_bootstrap_failed', { errorMessage: err.message });
  process.exit(1);
});
