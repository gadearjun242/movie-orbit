import { Router } from 'express';
import { z } from 'zod';
import { getConfigDiagnostics } from '../config/env.js';
import { validateBody } from '../middleware/errorHandler.js';

const EchoCheckSchema = z.object({
  clientVersion: z.string().min(1).max(32)
});

export function createApiV1Router(env) {
  const router = Router();

  router.get('/system/capabilities', (_req, res) => {
    const diagnostics = getConfigDiagnostics(env);
    res.status(200).json({
      apiVersion: 'v1',
      database: 'mongodb',
      telegramFlow: 'personal_channel_backend_mtproto',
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

  return router;
}
