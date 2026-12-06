import cookieParser from 'cookie-parser';
import express from 'express';
import { errorHandler, notFoundHandler } from './middleware/errorHandler.js';
import { requestLoggerMiddleware } from './middleware/requestLogger.js';
import { buildSecurityMiddleware } from './middleware/security.js';
import { createApiV1Router } from './routes/api.v1.routes.js';
import { createHealthRouter } from './routes/health.routes.js';
import { createMongoStore } from './services/dataStore.js';

export function createApp(env, options = {}) {
  const app = express();
  const store = options.store || createMongoStore();
  const { helmetMiddleware, corsMiddleware, apiLimiter, authLimiter } = buildSecurityMiddleware(env);

  app.disable('x-powered-by');
  app.use(requestLoggerMiddleware);
  app.use(helmetMiddleware);
  app.use(corsMiddleware);
  app.use(cookieParser());
  app.use(express.json({ limit: '1mb' }));

  app.use(createHealthRouter(env));
  app.use('/api/v1', apiLimiter, createApiV1Router(env, store, authLimiter));

  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
