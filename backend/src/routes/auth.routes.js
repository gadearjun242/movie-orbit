import { Router } from 'express';
import { z } from 'zod';
import { requireUserAuth } from '../middleware/auth.js';
import { ApiError, validateBody } from '../middleware/errorHandler.js';
import {
  randomTokenId,
  sha256Hex,
  signUserTokens,
  verifyTelegramLoginPayload,
  verifyUserRefreshToken
} from '../security/tokens.js';

const StartAuthSchema = z.object({
  deviceId: z.string().min(4).max(128),
  platform: z.string().max(32).optional(),
  appVersion: z.string().max(32).optional()
});

const CallbackSchema = z.object({
  id: z.union([z.number(), z.string()]),
  first_name: z.string().min(1).max(120),
  last_name: z.string().max(120).optional(),
  username: z.string().max(120).optional(),
  photo_url: z.string().max(512).optional(),
  auth_date: z.union([z.number(), z.string()]),
  hash: z.string().min(16).max(256),
  deviceId: z.string().min(4).max(128),
  platform: z.string().max(32).optional(),
  appVersion: z.string().max(32).optional()
});

const RefreshSchema = z.object({
  refreshToken: z.string().min(16).max(2048),
  deviceId: z.string().min(4).max(128)
});

export function createAuthRouter(env, store, authLimiter) {
  const router = Router();
  const requireUser = requireUserAuth(env, store);

  router.post('/start', authLimiter, validateBody(StartAuthSchema), async (req, res, next) => {
    try {
      if (!env.telegramBotToken || !env.telegramBotUsername) {
        return next(
          new ApiError(
            503,
            'TELEGRAM_NOT_CONFIGURED',
            'Telegram Login requires TELEGRAM_BOT_TOKEN and TELEGRAM_BOT_USERNAME on the backend.'
          )
        );
      }

      const nonce = randomTokenId(16);
      const nonceHash = sha256Hex(nonce);
      await store.createPairingChallenge({
        userId: `anon_${req.validatedBody.deviceId}`,
        nonceHash,
        status: 'PENDING',
        expiresAt: new Date(Date.now() + 10 * 60 * 1000)
      });

      const botHandle = env.telegramBotUsername.replace(/^@/, '');
      return res.status(200).json({
        stateNonce: nonce,
        botUsername: `@${botHandle}`,
        telegramDeepLink: `https://t.me/${botHandle}?start=login_${nonce}`,
        callbackRedirectUri: 'movieorbit://auth/telegram/callback',
        expiresInSeconds: 600
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/callback', authLimiter, validateBody(CallbackSchema), async (req, res, next) => {
    try {
      if (!env.telegramBotToken) {
        return next(
          new ApiError(503, 'TELEGRAM_NOT_CONFIGURED', 'Telegram Login is not configured on this server.')
        );
      }

      const { deviceId, platform, appVersion, ...tgFields } = req.validatedBody;
      const valid = verifyTelegramLoginPayload(tgFields, env.telegramBotToken);
      if (!valid) {
        return next(new ApiError(401, 'TELEGRAM_SIGNATURE_INVALID', 'Invalid or expired Telegram login payload.'));
      }

      const fullName = [tgFields.first_name, tgFields.last_name].filter(Boolean).join(' ').trim();
      const user = await store.upsertTelegramUser({
        telegramUserId: String(tgFields.id),
        displayName: fullName,
        username: tgFields.username ? `@${tgFields.username.replace(/^@/, '')}` : '',
        avatarUrl: tgFields.photo_url || ''
      });

      const tokens = signUserTokens(user, deviceId, env);
      await store.upsertDevice({
        userId: user.publicId,
        deviceId,
        platform: platform || 'android',
        appVersion: appVersion || '1.0.0',
        refreshTokenHash: tokens.refreshTokenHash
      });

      await store.upsertTelegramConnection(user.publicId, {
        telegramUserId: user.telegramUserId,
        status: 'CONNECTED'
      });

      const channel = await store.getTelegramChannel(user.publicId);

      return res.status(200).json({
        accessToken: tokens.accessToken,
        refreshToken: tokens.refreshToken,
        user: {
          id: user.publicId,
          displayName: user.displayName,
          username: user.username,
          avatarUrl: user.avatarUrl
        },
        personalChannel: {
          status: channel?.status || 'NOT_CREATED',
          channelTitle: channel?.channelTitle || 'MovieOrbit — My Movies'
        }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/refresh', authLimiter, validateBody(RefreshSchema), async (req, res, next) => {
    try {
      const { refreshToken, deviceId } = req.validatedBody;
      let claims;
      try {
        claims = verifyUserRefreshToken(refreshToken, env);
      } catch {
        return next(new ApiError(401, 'INVALID_REFRESH_TOKEN', 'Refresh token expired or invalid.'));
      }

      if (claims.deviceId !== deviceId) {
        return next(new ApiError(401, 'DEVICE_MISMATCH', 'Refresh token does not match this device.'));
      }

      const device = await store.findDevice(claims.sub, deviceId);
      if (!device || !device.refreshTokenHash || device.refreshTokenHash !== sha256Hex(refreshToken)) {
        return next(new ApiError(401, 'REFRESH_REVOKED', 'Refresh token has been revoked or reused.'));
      }

      const user = await store.findUserByPublicId(claims.sub);
      if (!user || user.accountStatus !== 'ACTIVE') {
        return next(new ApiError(401, 'ACCOUNT_INACTIVE', 'Account unavailable.'));
      }

      const nextTokens = signUserTokens(user, deviceId, env);
      await store.upsertDevice({
        userId: user.publicId,
        deviceId,
        refreshTokenHash: nextTokens.refreshTokenHash
      });

      return res.status(200).json({
        accessToken: nextTokens.accessToken,
        refreshToken: nextTokens.refreshToken
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/logout', requireUser, async (req, res, next) => {
    try {
      const deviceId = req.authClaims?.deviceId;
      if (deviceId) {
        await store.revokeDevice(req.user.publicId, deviceId);
      }
      return res.status(200).json({ ok: true });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/me', requireUser, async (req, res, next) => {
    try {
      const channel = await store.getTelegramChannel(req.user.publicId);
      return res.status(200).json({
        user: {
          id: req.user.publicId,
          displayName: req.user.displayName,
          username: req.user.username,
          avatarUrl: req.user.avatarUrl
        },
        personalChannel: {
          status: channel?.status || 'NOT_CREATED',
          channelTitle: channel?.channelTitle || 'MovieOrbit — My Movies',
          botUsername: channel?.botUsername || env.telegramBotUsername || ''
        }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/me', requireUser, async (req, res, next) => {
    try {
      await store.deleteUserAccount(req.user.publicId);
      return res.status(200).json({ deleted: true });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
