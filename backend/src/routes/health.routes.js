import { Router } from 'express';
import { getConfigDiagnostics } from '../config/env.js';
import { getMongoStatus } from '../db/mongo.js';

export function createHealthRouter(env) {
  const router = Router();

  router.get('/health', (_req, res) => {
    res.status(200).json({
      status: 'ok',
      service: 'movieorbit-backend',
      timestamp: new Date().toISOString()
    });
  });

  router.get('/ready', (_req, res) => {
    const mongo = getMongoStatus();
    const diagnostics = getConfigDiagnostics(env);
    const isReady = diagnostics.mongoConfigured ? mongo.connected : true;

    res.status(isReady ? 200 : 503).json({
      status: isReady ? 'ready' : 'degraded',
      database: {
        engine: 'mongodb',
        configured: diagnostics.mongoConfigured,
        connected: mongo.connected
      },
      integrations: {
        telegramMtprotoBackendOnly: diagnostics.telegramMtprotoConfigured,
        telegramBotWebhook: diagnostics.telegramBotConfigured,
        tmdbMetadata: diagnostics.tmdbConfigured,
        fcmPush: diagnostics.fcmConfigured,
        adsCdn: diagnostics.adsCdnConfigured
      },
      timestamp: new Date().toISOString()
    });
  });

  return router;
}
