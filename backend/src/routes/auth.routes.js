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
import {
  resolvePublicOrigin,
  syncBotStartUpdatesIfNeeded
} from '../services/telegramAuthChallengeService.js';

const StartAuthSchema = z.object({
  deviceId: z.string().min(4).max(128),
  platform: z.string().max(32).optional(),
  appVersion: z.string().max(32).optional()
});

const ExchangeSchema = z.object({
  nonce: z.string().regex(/^[a-f0-9]{16,128}$/i),
  claimCode: z.string().regex(/^[a-f0-9]{16,128}$/i),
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

async function issueSessionForTelegramProfile({
  store,
  env,
  telegramUserId,
  displayName,
  username,
  avatarUrl,
  deviceId,
  platform,
  appVersion
}) {
  const user = await store.upsertTelegramUser({
    telegramUserId: String(telegramUserId),
    displayName: displayName || 'MovieOrbit Viewer',
    username: username ? `@${String(username).replace(/^@/, '')}` : '',
    avatarUrl: avatarUrl || ''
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

  return {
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
      channelTitle: channel?.channelTitle || 'MovieOrbit — My Movies',
      botUsername: channel?.botUsername || env.telegramBotUsername || ''
    }
  };
}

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
        deviceId: req.validatedBody.deviceId,
        kind: 'LOGIN',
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

  router.post('/phone-start', authLimiter, validateBody(StartAuthSchema), async (req, res, next) => {
    try {
      if (!env.telegramBotToken || !env.telegramBotUsername || !env.telegramApiId || !env.telegramApiHash) {
        return next(
          new ApiError(
            503,
            'TELEGRAM_PHONE_LOGIN_NOT_CONFIGURED',
            'Phone & Telegram Code login requires Telegram MTProto and Bot credentials on the backend.'
          )
        );
      }

      const nonce = randomTokenId(16);
      const nonceHash = sha256Hex(nonce);
      await store.createPairingChallenge({
        userId: `anon_${req.validatedBody.deviceId}`,
        deviceId: req.validatedBody.deviceId,
        kind: 'LOGIN',
        nonceHash,
        status: 'PENDING',
        expiresAt: new Date(Date.now() + 10 * 60 * 1000)
      });

      const botHandle = env.telegramBotUsername.replace(/^@/, '');
      return res.status(200).json({
        configured: true,
        stateNonce: nonce,
        botUsername: `@${botHandle}`,
        apiId: env.telegramApiId,
        apiHash: env.telegramApiHash,
        expiresInSeconds: 600
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/status', async (req, res, next) => {
    try {
      const nonce = typeof req.query.nonce === 'string' ? req.query.nonce.trim() : '';
      const deviceId = typeof req.query.deviceId === 'string' ? req.query.deviceId.trim() : '';
      if (!/^[a-f0-9]{16,128}$/i.test(nonce) || deviceId.length < 4 || deviceId.length > 128) {
        return next(new ApiError(400, 'INVALID_STATUS_QUERY', 'Valid nonce and deviceId query parameters are required.'));
      }

      const nonceHash = sha256Hex(nonce);
      let challenge = await store.findPairingChallengeByNonceHash(nonceHash);
      if (!challenge || challenge.kind !== 'LOGIN' || challenge.deviceId !== deviceId) {
        return next(new ApiError(404, 'AUTH_CHALLENGE_NOT_FOUND', 'Login challenge not found for this device.'));
      }

      if (new Date(challenge.expiresAt).getTime() < Date.now() && challenge.status === 'PENDING') {
        await store.updatePairingChallenge(nonceHash, { status: 'EXPIRED' });
        return res.status(200).json({ status: 'EXPIRED' });
      }

      if (challenge.status === 'EXPIRED') {
        return res.status(200).json({ status: 'EXPIRED' });
      }

      if (challenge.status === 'CONSUMED') {
        return res.status(200).json({ status: 'CONSUMED' });
      }

      if (challenge.status === 'PENDING') {
        await syncBotStartUpdatesIfNeeded({
          env,
          store,
          origin: resolvePublicOrigin(req, env)
        });
        challenge = await store.findPairingChallengeByNonceHash(nonceHash);
      }

      if (challenge?.status === 'CONFIRMED' && challenge.telegramUser?.id) {
        const consumed = await store.consumeConfirmedChallenge(nonceHash, deviceId);
        if (!consumed) {
          return res.status(200).json({ status: 'CONSUMED' });
        }

        const fullName = [consumed.telegramUser.firstName, consumed.telegramUser.lastName]
          .filter(Boolean)
          .join(' ')
          .trim();

        const session = await issueSessionForTelegramProfile({
          store,
          env,
          telegramUserId: consumed.telegramUser.id,
          displayName: fullName,
          username: consumed.telegramUser.username,
          avatarUrl: '',
          deviceId
        });

        return res.status(200).json({
          status: 'CONNECTED',
          ...session
        });
      }

      return res.status(200).json({ status: 'PENDING' });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/return', async (req, res) => {
    const nonce = typeof req.query.nonce === 'string' ? req.query.nonce.trim() : '';
    const claim = typeof req.query.claim === 'string' ? req.query.claim.trim() : '';
    res.setHeader('Content-Security-Policy', "default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'");
    res.setHeader('Cache-Control', 'no-store');

    if (!/^[a-f0-9]{16,128}$/i.test(nonce) || !/^[a-f0-9]{16,128}$/i.test(claim)) {
      return res
        .status(400)
        .type('html')
        .send(
          '<!doctype html><html><body style="background:#0D1117;color:#F7F8FA;font-family:sans-serif;padding:32px;text-align:center"><h2>Invalid sign-in link</h2><p>Return to MovieOrbit and start sign-in again.</p></body></html>'
        );
    }

    const challenge = await store.findPairingChallengeByNonceHash(sha256Hex(nonce));
    const validClaim =
      challenge &&
      challenge.kind === 'LOGIN' &&
      challenge.claimCodeHash === sha256Hex(claim) &&
      new Date(challenge.expiresAt).getTime() >= Date.now() &&
      (challenge.status === 'CONFIRMED' || challenge.status === 'CONSUMED');

    if (!validClaim) {
      return res
        .status(410)
        .type('html')
        .send(
          '<!doctype html><html><body style="background:#0D1117;color:#F7F8FA;font-family:sans-serif;padding:32px;text-align:center"><h2>Sign-in link expired</h2><p>Switch back to MovieOrbit and tap Continue with Telegram to try again.</p></body></html>'
        );
    }

    const deepLink = `movieorbit://auth/telegram/callback?nonce=${encodeURIComponent(nonce)}&claim=${encodeURIComponent(claim)}`;
    return res
      .status(200)
      .type('html')
      .send(`<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <meta http-equiv="refresh" content="0;url=${deepLink}" />
  <title>Return to MovieOrbit</title>
  <style>
    body{margin:0;min-height:100vh;display:grid;place-items:center;background:#0D1117;color:#F7F8FA;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;padding:24px}
    .card{max-width:400px;width:100%;background:#171D26;border:1px solid #2A323D;border-radius:20px;padding:28px;text-align:center}
    .badge{display:inline-block;background:rgba(53,201,138,.16);color:#35C98A;padding:6px 14px;border-radius:999px;font-size:13px;font-weight:600;margin-bottom:14px}
    h1{margin:0 0 10px;font-size:22px}
    p{margin:0 0 22px;color:#A9B0BA;font-size:15px;line-height:1.5}
    .btn{display:block;background:#FF3D00;color:#0D1117;text-decoration:none;font-weight:700;padding:14px 20px;border-radius:999px;font-size:15px}
  </style>
</head>
<body>
  <main class="card">
    <div class="badge">Telegram Confirmed</div>
    <h1>Return to MovieOrbit</h1>
    <p>Your Telegram account has been verified. Tap below if MovieOrbit does not open automatically.</p>
    <a class="btn" href="${deepLink}">Open MovieOrbit</a>
  </main>
</body>
</html>`);
  });

  router.post('/exchange', authLimiter, validateBody(ExchangeSchema), async (req, res, next) => {
    try {
      const { nonce, claimCode, deviceId, platform, appVersion } = req.validatedBody;
      const nonceHash = sha256Hex(nonce);
      const existing = await store.findPairingChallengeByNonceHash(nonceHash);

      if (!existing || existing.kind !== 'LOGIN' || existing.deviceId !== deviceId) {
        return next(new ApiError(401, 'AUTH_CHALLENGE_INVALID', 'Sign-in challenge is invalid for this device.'));
      }
      if (new Date(existing.expiresAt).getTime() < Date.now()) {
        await store.updatePairingChallenge(nonceHash, { status: 'EXPIRED' });
        return next(new ApiError(401, 'AUTH_CHALLENGE_EXPIRED', 'Sign-in challenge expired. Please try again.'));
      }

      const consumed = await store.consumeConfirmedChallenge(nonceHash, deviceId, sha256Hex(claimCode));
      if (!consumed || !consumed.telegramUser?.id) {
        return next(new ApiError(401, 'AUTH_CLAIM_INVALID', 'Sign-in claim is invalid or has already been used.'));
      }

      const fullName = [consumed.telegramUser.firstName, consumed.telegramUser.lastName]
        .filter(Boolean)
        .join(' ')
        .trim();

      const session = await issueSessionForTelegramProfile({
        store,
        env,
        telegramUserId: consumed.telegramUser.id,
        displayName: fullName,
        username: consumed.telegramUser.username,
        avatarUrl: '',
        deviceId,
        platform,
        appVersion
      });

      return res.status(200).json(session);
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
      const session = await issueSessionForTelegramProfile({
        store,
        env,
        telegramUserId: String(tgFields.id),
        displayName: fullName,
        username: tgFields.username || '',
        avatarUrl: tgFields.photo_url || '',
        deviceId,
        platform,
        appVersion
      });

      return res.status(200).json(session);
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
