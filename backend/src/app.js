import cookieParser from 'cookie-parser';
import express from 'express';
import { connectMongo } from './db/mongo.js';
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

  if (!options.store && env.mongoUri) {
    app.use(async (req, _res, next) => {
      if (req.path === '/health') return next();
      try {
        await connectMongo(env);
        return next();
      } catch (err) {
        return next(err);
      }
    });
  }

  app.use(createHealthRouter(env));
  app.use('/api/v1', apiLimiter, createApiV1Router(env, store, authLimiter));

  app.use(notFoundHandler);
  app.use(errorHandler);

  return app;
}
