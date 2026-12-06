import path from 'node:path';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';

const ENV_FILE_PATH = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../.env');
dotenv.config({ path: ENV_FILE_PATH });

const REQUIRED_IN_PRODUCTION = [
  'MONGODB_URI',
  'JWT_ACCESS_SECRET',
  'JWT_REFRESH_SECRET',
  'SESSION_ENVELOPE_KEY',
  'TELEGRAM_API_ID',
  'TELEGRAM_API_HASH',
  'TELEGRAM_BOT_TOKEN',
  'TELEGRAM_WEBHOOK_SECRET'
];

export function loadEnv(source = process.env) {
  const nodeEnv = source.NODE_ENV || 'development';
  const port = Number.parseInt(source.PORT || '3000', 10);
  const minPort = nodeEnv === 'test' ? 0 : 1;

  if (Number.isNaN(port) || port < minPort || port > 65535) {
    throw new Error('Invalid PORT environment variable.');
  }

  if (nodeEnv === 'production') {
    const missing = REQUIRED_IN_PRODUCTION.filter((key) => !source[key] || !String(source[key]).trim());
    if (missing.length > 0) {
      throw new Error(`Missing required production environment variables: ${missing.join(', ')}`);
    }
  }

  const allowedOrigins = (source.ALLOWED_ORIGINS || 'http://localhost:5173,http://localhost:3000')
    .split(',')
    .map((origin) => origin.trim())
    .filter(Boolean);

  return Object.freeze({
    nodeEnv,
    isProduction: nodeEnv === 'production',
    port,
    appBaseUrl: source.APP_BASE_URL || 'http://localhost:5173',
    apiBaseUrl: source.API_BASE_URL || `http://localhost:${port}/api/v1`,
    allowedOrigins,
    mongoUri: source.MONGODB_URI || '',
    mongoDbName: source.MONGODB_DB_NAME || 'movieorbit',
    redisUrl: source.REDIS_URL || '',
    jwtAccessSecret: source.JWT_ACCESS_SECRET || '',
    jwtRefreshSecret: source.JWT_REFRESH_SECRET || '',
    sessionEnvelopeKey: source.SESSION_ENVELOPE_KEY || '',
    telegramApiId: source.TELEGRAM_API_ID ? Number.parseInt(source.TELEGRAM_API_ID, 10) : null,
    telegramApiHash: source.TELEGRAM_API_HASH || '',
    telegramBotToken: source.TELEGRAM_BOT_TOKEN || '',
    telegramBotUsername: source.TELEGRAM_BOT_USERNAME || '',
    telegramWebhookSecret: source.TELEGRAM_WEBHOOK_SECRET || '',
    telegramSourceChannelId: source.TELEGRAM_SOURCE_CHANNEL_ID || '',
    tmdbApiKey: source.TMDB_API_KEY || '',
    tmdbBaseUrl: source.TMDB_BASE_URL || 'https://api.themoviedb.org/3',
    fcmProjectId: source.FCM_PROJECT_ID || '',
    fcmServiceAccountJsonBase64: source.FCM_SERVICE_ACCOUNT_JSON_BASE64 || '',
    fcmServiceAccountJson: source.FCM_SERVICE_ACCOUNT_JSON || '',
    adAssetBaseUrl: source.AD_ASSET_BASE_URL || '',
    adminBootstrapEmail: source.ADMIN_BOOTSTRAP_EMAIL || '',
    adminBootstrapPassword: source.ADMIN_BOOTSTRAP_PASSWORD || '',
    cronSecret: source.CRON_SECRET || ''
  });
}

export function getConfigDiagnostics(env) {
  const hasServiceAccount = Boolean(
    (env.fcmServiceAccountJson && env.fcmServiceAccountJson.includes('private_key')) ||
      (env.fcmServiceAccountJsonBase64 && env.fcmServiceAccountJsonBase64.length > 16)
  );
  return {
    mongoConfigured: Boolean(env.mongoUri),
    telegramMtprotoConfigured: Boolean(env.telegramApiId && env.telegramApiHash),
    telegramBotConfigured: Boolean(env.telegramBotToken && env.telegramWebhookSecret),
    tmdbConfigured: Boolean(env.tmdbApiKey),
    fcmConfigured: Boolean(env.fcmProjectId || hasServiceAccount),
    adsCdnConfigured: Boolean(env.adAssetBaseUrl)
  };
}
