import { Router } from 'express';
import { z } from 'zod';
import { getConfigDiagnostics } from '../config/env.js';
import { validateBody } from '../middleware/errorHandler.js';
import { createAdminRouter } from './admin.routes.js';
import { createAdsRouter } from './ads.routes.js';
import { createAnalyticsRouter } from './analytics.routes.js';
import { createAuthRouter } from './auth.routes.js';
import { createMoviesRouter } from './movies.routes.js';
import { createTelegramRouter } from './telegram.routes.js';
import { createUserRouter } from './user.routes.js';

const EchoCheckSchema = z.object({
  clientVersion: z.string().min(1).max(32)
});

export function createApiV1Router(env, store, authLimiter) {
  const router = Router();

  router.get('/system/capabilities', (_req, res) => {
    const diagnostics = getConfigDiagnostics(env);
    res.status(200).json({
      apiVersion: 'v1',
      database: 'mongodb',
      telegramFlow: 'personal_channel_tdlib_direct',
      tdlibDirectStreaming: diagnostics.telegramMtprotoConfigured,
      maxDirectStreamBytes: 2147483648,
      deviceStoresApiCredentials: false,
      catalogReady: diagnostics.mongoConfigured,
      adsEnabled: diagnostics.adsCdnConfigured,
      integrations: diagnostics
    });
  });

  router.post('/system/handshake', validateBody(EchoCheckSchema), (req, res) => {
    res.status(200).json({
      ok: true,
      clientVersion: req.validatedBody.clientVersion,
      serverTimeUtc: new Date().toISOString()
    });
  });

  router.use('/auth/telegram', createAuthRouter(env, store, authLimiter));
  router.use('/auth', createAuthRouter(env, store, authLimiter));
  router.use('/', createMoviesRouter(env, store));
  router.use('/', createUserRouter(env, store));
  router.use('/telegram', createTelegramRouter(env, store));
  router.use('/ads', createAdsRouter(env, store));
  router.use('/analytics', createAnalyticsRouter(env, store));
  router.use('/admin', createAdminRouter(env, store, authLimiter));

  return router;
}
