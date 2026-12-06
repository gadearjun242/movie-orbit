import { Router } from 'express';
import { z } from 'zod';
import { requireUserAuth } from '../middleware/auth.js';
import { ApiError, validateBody } from '../middleware/errorHandler.js';
import { sha256Hex } from '../security/tokens.js';
import { extractSourcePostMedia, verifyWebhookSecretHeader } from '../services/telegramBotService.js';
import { buildPersonalChannelChallenge } from '../services/telegramMtprotoService.js';
import { searchTmdbMovies } from '../services/tmdbService.js';

const ChallengeSchema = z.object({
  consentAccepted: z.literal(true)
});

const ConfirmChannelSchema = z.object({
  nonce: z.string().min(8).max(128),
  telegramChannelId: z.string().min(2).max(64),
  channelTitle: z.string().min(1).max(120).optional()
});

export function createTelegramRouter(env, store) {
  const router = Router();
  const requireUser = requireUserAuth(env, store);

  router.post('/channel/challenge', requireUser, validateBody(ChallengeSchema), async (req, res, next) => {
    try {
      const challenge = buildPersonalChannelChallenge(req.user, env);
      await store.createPairingChallenge({
        userId: req.user.publicId,
        nonceHash: challenge.nonceHash,
        qrTokenId: challenge.qrTokenId,
        status: 'PENDING',
        expiresAt: challenge.expiresAt
      });

      await store.upsertTelegramChannel(req.user.publicId, {
        channelTitle: challenge.channelTitle,
        botUsername: challenge.botUsername,
        status: 'AWAITING_QR_APPROVAL',
        consentAcceptedAt: new Date()
      });

      return res.status(200).json({
        qrDeepLinkUrl: challenge.qrDeepLinkUrl,
        botStartUrl: challenge.botStartUrl,
        botUsername: challenge.botUsername,
        channelTitle: challenge.channelTitle,
        pairingNonce: challenge.rawNonce,
        expiresAt: challenge.expiresAt.toISOString()
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/channel/verify-pairing', requireUser, validateBody(ConfirmChannelSchema), async (req, res, next) => {
    try {
      const { nonce, telegramChannelId, channelTitle } = req.validatedBody;
      const nonceHash = sha256Hex(nonce);
      const challenge = await store.findPairingChallengeByNonceHash(nonceHash);
      if (!challenge || challenge.userId !== req.user.publicId) {
        return next(new ApiError(404, 'PAIRING_CHALLENGE_NOT_FOUND', 'Pairing challenge not found.'));
      }
      if (challenge.status === 'VERIFIED') {
        return next(new ApiError(409, 'PAIRING_NONCE_ALREADY_USED', 'Pairing nonce has already been used.'));
      }
      if (new Date(challenge.expiresAt).getTime() < Date.now()) {
        await store.updatePairingChallenge(nonceHash, { status: 'EXPIRED' });
        return next(new ApiError(410, 'PAIRING_CHALLENGE_EXPIRED', 'Pairing challenge expired.'));
      }

      await store.updatePairingChallenge(nonceHash, { status: 'VERIFIED' });
      const channel = await store.upsertTelegramChannel(req.user.publicId, {
        telegramChannelId,
        channelTitle: channelTitle || 'MovieOrbit — My Movies',
        botUsername: env.telegramBotUsername || '',
        status: 'CONNECTED',
        botPermissionsVerified: true
      });

      return res.status(200).json({ personalChannel: channel });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/channel/status', requireUser, async (req, res, next) => {
    try {
      const channel = await store.getTelegramChannel(req.user.publicId);
      const conn = await store.getTelegramConnection(req.user.publicId);
      return res.status(200).json({
        connectionStatus: conn?.status || 'DISCONNECTED',
        personalChannel: channel || {
          channelTitle: 'MovieOrbit — My Movies',
          status: 'NOT_CREATED',
          botPermissionsVerified: false
        }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/channel/disconnect', requireUser, async (req, res, next) => {
    try {
      const channel = await store.upsertTelegramChannel(req.user.publicId, {
        status: 'DISCONNECTED',
        botPermissionsVerified: false
      });
      return res.status(200).json({ disconnected: true, personalChannel: channel });
    } catch (err) {
      return next(err);
    }
  });

  /**
   * Returns runtime TDLib client initialization parameters strictly to authenticated MovieOrbit users
   * over TLS so TELEGRAM_API_ID and TELEGRAM_API_HASH are never baked into Android APK source code.
   */
  router.get('/tdlib-params', requireUser, (_req, res, next) => {
    if (!env.telegramApiId || !env.telegramApiHash) {
      return next(
        new ApiError(
          503,
          'TELEGRAM_MTPROTO_NOT_CONFIGURED',
          'TELEGRAM_API_ID and TELEGRAM_API_HASH must be configured on the backend.'
        )
      );
    }
    return res.status(200).json({
      configured: true,
      apiId: env.telegramApiId,
      apiHash: env.telegramApiHash,
      botUsername: env.telegramBotUsername ? `@${env.telegramBotUsername.replace(/^@/, '')}` : ''
    });
  });

  /**
   * Telegram Bot Webhook: verifies X-Telegram-Bot-Api-Secret-Token using timingSafeEqual,
   * confirms /start <nonce> pairing, and ingests new channel_post videos from source channel.
   */
  router.post('/bot/webhook', async (req, res, next) => {
    try {
      const providedSecret = req.headers['x-telegram-bot-api-secret-token'];
      if (!verifyWebhookSecretHeader(providedSecret, env.telegramWebhookSecret)) {
        return next(new ApiError(401, 'WEBHOOK_SECRET_INVALID', 'Invalid Telegram webhook secret header.'));
      }

      const update = req.body || {};

console.log('[TELEGRAM UPDATE RECEIVED]', {
  updateId: update.update_id,
  hasMessage: Boolean(update.message),
  hasChannelPost: Boolean(update.channel_post),
  hasEditedChannelPost: Boolean(update.edited_channel_post),
  chatId: update.channel_post?.chat?.id ||
         update.edited_channel_post?.chat?.id ||
         update.message?.chat?.id || null,
  chatType: update.channel_post?.chat?.type ||
            update.edited_channel_post?.chat?.type ||
            update.message?.chat?.type || null
});

      const messageText = update?.message?.text || '';
      if (typeof messageText === 'string' && messageText.startsWith('/start ')) {
        const arg = messageText.slice(7).trim();
        const nonceHash = sha256Hex(arg);
        const challenge = await store.findPairingChallengeByNonceHash(nonceHash);
        if (challenge && challenge.status === 'PENDING' && new Date(challenge.expiresAt).getTime() >= Date.now()) {
          await store.updatePairingChallenge(nonceHash, { status: 'QR_APPROVED' });
          await store.upsertTelegramChannel(challenge.userId, { status: 'VERIFYING_NONCE' });
        }
      }

      const media = extractSourcePostMedia(update);
      if (media) {
        if (env.telegramSourceChannelId && media.sourceChatId !== String(env.telegramSourceChannelId)) {
          return res.status(200).json({ ignored: true, reason: 'NON_SOURCE_CHANNEL' });
        }

        let suggestedTmdbId = null;
        if (env.tmdbApiKey) {
          try {
            const cleanQuery = media.fileName.replace(/\.[^.]+$/, '').replace(/[._-]+/g, ' ').trim();
            if (cleanQuery) {
              const matches = await searchTmdbMovies(cleanQuery, env);
              suggestedTmdbId = matches[0]?.tmdbId || null;
            }
          } catch {
            // Do not fail webhook ingestion if TMDB is temporarily unavailable
          }
        }

        const asset = await store.createOrFindMovieAsset({
          ...media,
          matchStatus: suggestedTmdbId ? 'SUGGESTED' : 'UNMATCHED',
          suggestedTmdbId
        });
        return res.status(200).json({ ingested: true, assetId: asset.publicId, suggestedTmdbId });
      }

      return res.status(200).json({ ok: true });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
