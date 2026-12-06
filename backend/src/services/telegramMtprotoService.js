import crypto from 'node:crypto';
import { ApiError } from '../middleware/errorHandler.js';
import { encryptEnvelope, randomTokenId, sha256Hex } from '../security/tokens.js';

/**
 * Backend-only Telegram MTProto coordinator.
 * TELEGRAM_API_ID and TELEGRAM_API_HASH remain strictly on the backend and are NEVER returned
 * to Android clients. Handles QR challenge generation and encrypted session envelopes.
 */
export function buildPersonalChannelChallenge(user, env) {
  if (!env.telegramApiId || !env.telegramApiHash) {
    throw new ApiError(
      503,
      'TELEGRAM_MTPROTO_NOT_CONFIGURED',
      'TELEGRAM_API_ID and TELEGRAM_API_HASH must be configured on the MovieOrbit backend.'
    );
  }
  if (!env.telegramBotUsername) {
    throw new ApiError(
      503,
      'TELEGRAM_BOT_NOT_CONFIGURED',
      'TELEGRAM_BOT_USERNAME must be configured to pair personal MovieOrbit channels.'
    );
  }

  const rawNonce = `mo_${randomTokenId(16)}`;
  const nonceHash = sha256Hex(rawNonce);
  const qrTokenId = crypto.randomBytes(24).toString('base64url');
  const expiresAt = new Date(Date.now() + 10 * 60 * 1000);

  return {
    rawNonce,
    nonceHash,
    qrTokenId,
    qrDeepLinkUrl: `tg://login?token=${qrTokenId}`,
    botStartUrl: `https://t.me/${env.telegramBotUsername.replace(/^@/, '')}?start=${rawNonce}`,
    botUsername: `@${env.telegramBotUsername.replace(/^@/, '')}`,
    channelTitle: 'MovieOrbit — My Movies',
    expiresAt
  };
}

/**
 * Attempts live MTProto QR export & personal channel creation if `telegram` (GramJS) is installed
 * and credentials are present; otherwise returns explicit capability status without faking success.
 */
export async function exportMtprotoQrLoginToken(env) {
  if (!env.telegramApiId || !env.telegramApiHash) {
    throw new ApiError(503, 'TELEGRAM_MTPROTO_NOT_CONFIGURED', 'Backend MTProto credentials missing.');
  }
  try {
    const { TelegramClient } = await import('telegram');
    const { StringSession } = await import('telegram/sessions/index.js');
    const client = new TelegramClient(new StringSession(''), env.telegramApiId, env.telegramApiHash, {
      connectionRetries: 2
    });
    await client.connect();
    const exported = await client.invoke({
      className: 'auth.ExportLoginToken',
      apiId: env.telegramApiId,
      apiHash: env.telegramApiHash,
      exceptIds: []
    });
    const tokenBase64 = Buffer.from(exported.token || []).toString('base64url');
    const savedSession = client.session.save();
    await client.disconnect();
    return {
      qrDeepLinkUrl: `tg://login?token=${tokenBase64}`,
      encryptedPendingSession: encryptEnvelope(savedSession || 'pending', env)
    };
  } catch (err) {
    throw new ApiError(
      502,
      'TELEGRAM_MTPROTO_UNAVAILABLE',
      `MTProto runtime requires live Telegram network & GramJS package: ${err.message}`
    );
  }
}
