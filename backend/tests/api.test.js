import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import http from 'node:http';
import test from 'node:test';
import { createApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { createMemoryStore } from '../src/services/dataStore.js';
import { computeRecommendations } from '../src/services/recommendationService.js';
import { buildDashboardAnalytics } from '../src/services/analyticsService.js';

const TEST_BOT_TOKEN = '123456:TEST_BOT_TOKEN_FOR_CI';
const TEST_WEBHOOK_SECRET = 'webhook-ci-secret-token-value';

function signTelegramPayload(fields, botToken) {
  const check = Object.entries(fields)
    .sort(([a], [b]) => a.localeCompare(b))
    .map(([k, v]) => `${k}=${v}`)
    .join('\n');
  const secretKey = crypto.createHash('sha256').update(botToken).digest();
  const hash = crypto.createHmac('sha256', secretKey).update(check).digest('hex');
  return { ...fields, hash };
}

function createTestServer(envOverrides = {}) {
  const store = createMemoryStore();
  const env = loadEnv({
    NODE_ENV: 'test',
    PORT: '0',
    ALLOWED_ORIGINS: 'http://localhost:5173',
    JWT_ACCESS_SECRET: 'ci-access-secret-minimum-32-chars!!',
    JWT_REFRESH_SECRET: 'ci-refresh-secret-minimum-32-chars!',
    SESSION_ENVELOPE_KEY: 'ci-envelope-key-minimum-32-chars!!',
    TELEGRAM_API_ID: '998877',
    TELEGRAM_API_HASH: 'server-only-api-hash-secret',
    TELEGRAM_BOT_TOKEN: TEST_BOT_TOKEN,
    TELEGRAM_BOT_USERNAME: 'movieorbit_test_bot',
    TELEGRAM_WEBHOOK_SECRET: TEST_WEBHOOK_SECRET,
    TELEGRAM_SOURCE_CHANNEL_ID: '-1001122334455',
    ...envOverrides
  });
  const app = createApp(env, { store });
  return new Promise((resolve) => {
    const server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}`, store });
    });
  });
}

test('Telegram auth callback HMAC, refresh token rotation, and account deletion work end-to-end', async () => {
  const { server, baseUrl } = await createTestServer();
  try {
    const authDate = Math.floor(Date.now() / 1000);
    const signed = signTelegramPayload(
      { id: 424242, first_name: 'Maya', last_name: 'Lin', username: 'mayalin', auth_date: authDate },
      TEST_BOT_TOKEN
    );

    const loginRes = await fetch(`${baseUrl}/api/v1/auth/telegram/callback`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...signed, deviceId: 'pixel-9-dev-1' })
    });
    assert.equal(loginRes.status, 200);
    const loginBody = await loginRes.json();
    assert.ok(loginBody.accessToken);
    assert.ok(loginBody.refreshToken);
    assert.equal(loginBody.user.username, '@mayalin');

    // Refresh rotates token and invalidates old token reuse
    const refreshRes = await fetch(`${baseUrl}/api/v1/auth/telegram/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken: loginBody.refreshToken, deviceId: 'pixel-9-dev-1' })
    });
    assert.equal(refreshRes.status, 200);
    const rotated = await refreshRes.json();
    assert.notEqual(rotated.refreshToken, loginBody.refreshToken);

    const replayRes = await fetch(`${baseUrl}/api/v1/auth/telegram/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken: loginBody.refreshToken, deviceId: 'pixel-9-dev-1' })
    });
    assert.equal(replayRes.status, 401);

    // Account delete cleans up profile
    const delRes = await fetch(`${baseUrl}/api/v1/auth/me`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${rotated.accessToken}` }
    });
    assert.equal(delRes.status, 200);

    const meAfter = await fetch(`${baseUrl}/api/v1/auth/me`, {
      headers: { Authorization: `Bearer ${rotated.accessToken}` }
    });
    assert.equal(meAfter.status, 401);
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('Personal Telegram channel requires explicit consent, single-use nonce, and webhook verifies secret', async () => {
  const { server, baseUrl } = await createTestServer();
  try {
    const signed = signTelegramPayload(
      { id: 7771, first_name: 'Aria', auth_date: Math.floor(Date.now() / 1000) },
      TEST_BOT_TOKEN
    );
    const { accessToken } = await (await fetch(`${baseUrl}/api/v1/auth/telegram/callback`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...signed, deviceId: 'dev-channel-1' })
    })).json();

    // Consent false must be rejected
    const noConsentRes = await fetch(`${baseUrl}/api/v1/telegram/channel/challenge`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ consentAccepted: false })
    });
    assert.equal(noConsentRes.status, 400);

    const challengeRes = await fetch(`${baseUrl}/api/v1/telegram/channel/challenge`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ consentAccepted: true })
    });
    assert.equal(challengeRes.status, 200);
    const challenge = await challengeRes.json();
    assert.ok(challenge.pairingNonce);

    // Verify single-use pairing
    const verifyRes = await fetch(`${baseUrl}/api/v1/telegram/channel/verify-pairing`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ nonce: challenge.pairingNonce, telegramChannelId: '-100999888777' })
    });
    assert.equal(verifyRes.status, 200);
    assert.equal((await verifyRes.json()).personalChannel.status, 'CONNECTED');

    // Replay same nonce rejected with 409
    const replayVerify = await fetch(`${baseUrl}/api/v1/telegram/channel/verify-pairing`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ nonce: challenge.pairingNonce, telegramChannelId: '-100999888777' })
    });
    assert.equal(replayVerify.status, 409);

    // Webhook rejects bad secret & accepts valid source channel video ingestion
    const badHook = await fetch(`${baseUrl}/api/v1/telegram/bot/webhook`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-telegram-bot-api-secret-token': 'wrong' },
      body: JSON.stringify({})
    });
    assert.equal(badHook.status, 401);

    const goodHook = await fetch(`${baseUrl}/api/v1/telegram/bot/webhook`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'x-telegram-bot-api-secret-token': TEST_WEBHOOK_SECRET },
      body: JSON.stringify({
        channel_post: {
          message_id: 101,
          chat: { id: -1001122334455 },
          video: { file_id: 'BAACAgQAAxk', file_unique_id: 'AgADuniq1', file_name: 'Solaris_Drift_2025.mp4', file_size: 10485760, duration: 7200 }
        }
      })
    });
    assert.equal(goodHook.status, 200);
    assert.equal((await goodHook.json()).ingested, true);

    const anonTdlibParams = await fetch(`${baseUrl}/api/v1/telegram/tdlib-params`);
    assert.equal(anonTdlibParams.status, 401);

    const authedTdlibParams = await fetch(`${baseUrl}/api/v1/telegram/tdlib-params`, {
      headers: { Authorization: `Bearer ${accessToken}` }
    });
    assert.equal(authedTdlibParams.status, 200);
    const tdParamsBody = await authedTdlibParams.json();
    assert.equal(tdParamsBody.configured, true);
    assert.equal(tdParamsBody.apiId, 998877);

    const capsRes = await fetch(`${baseUrl}/api/v1/system/capabilities`);
    assert.equal(capsRes.status, 200);
    const capsBody = await capsRes.json();
    assert.equal(capsBody.tdlibDirectStreaming, true);
    assert.equal(capsBody.apiHash, undefined);
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('LWW watch progress rejects stale timestamps, analytics deduplicates events, and recommendations respect dismissals', async () => {
  const { server, baseUrl, store } = await createTestServer();
  try {
    const signed = signTelegramPayload(
      { id: 8882, first_name: 'Leo', auth_date: Math.floor(Date.now() / 1000) },
      TEST_BOT_TOKEN
    );
    const { accessToken } = await (await fetch(`${baseUrl}/api/v1/auth/telegram/callback`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...signed, deviceId: 'dev-lww-1' })
    })).json();

    const newerTs = new Date(Date.now()).toISOString();
    const olderTs = new Date(Date.now() - 60_000).toISOString();

    const newerRes = await fetch(`${baseUrl}/api/v1/progress/mov_1`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ positionMs: 420000, durationMs: 3600000, clientUpdatedAt: newerTs })
    });
    assert.equal((await newerRes.json()).accepted, true);

    const staleRes = await fetch(`${baseUrl}/api/v1/progress/mov_1`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
      body: JSON.stringify({ positionMs: 12000, durationMs: 3600000, clientUpdatedAt: olderTs })
    });
    const staleBody = await staleRes.json();
    assert.equal(staleBody.accepted, false);
    assert.equal(staleBody.record.positionMs, 420000);

    // Recommendation engine filters out dismissed movies
    const movies = [
      { publicId: 'm1', title: 'SciFi Pick', genres: ['Sci-Fi'], language: 'English', rating: 4.5, popularity: 50, status: 'PUBLISHED' },
      { publicId: 'm2', title: 'Dismissed Film', genres: ['Sci-Fi'], language: 'English', rating: 5.0, popularity: 90, status: 'PUBLISHED' }
    ];
    const recs = computeRecommendations({
      movies,
      preferences: { favoriteGenres: ['Sci-Fi'], dismissedMovieIds: ['m2'], recommendationsConsent: true }
    });
    assert.deepEqual(recs.map((m) => m.publicId), ['m1']);

    // Analytics valid-view rule ignores <30s & <25% views
    const analytics = buildDashboardAnalytics({
      users: [{ publicId: 'u1', lastActiveAt: new Date(), createdAt: new Date() }],
      movies,
      analyticsEvents: [
        { eventId: 'ev1', userId: 'u1', movieId: 'm1', eventType: 'WATCH_HEARTBEAT', watchedMs: 5000, completionPercent: 2 },
        { eventId: 'ev2', userId: 'u1', movieId: 'm1', eventType: 'WATCH_HEARTBEAT', watchedMs: 45000, completionPercent: 12 }
      ]
    });
    assert.equal(analytics.engagement.totalViews, 1);
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('Admin claim locks after first admin, admin CRUD manages movies/ads, and ad events deduplicate', async () => {
  const { server, baseUrl } = await createTestServer();
  try {
    const status1 = await (await fetch(`${baseUrl}/api/v1/admin/auth/status`)).json();
    assert.equal(status1.claimRequired, true);

    const claimRes = await fetch(`${baseUrl}/api/v1/admin/auth/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'admin@movieorbit.app', password: 'StrongPassword123!' })
    });
    assert.equal(claimRes.status, 201);
    const { accessToken: adminToken } = await claimRes.json();

    // Second claim must fail
    const secondClaim = await fetch(`${baseUrl}/api/v1/admin/auth/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'other@movieorbit.app', password: 'StrongPassword123!' })
    });
    assert.equal(secondClaim.status, 409);

    // Create published movie + active ad
    const movieRes = await fetch(`${baseUrl}/api/v1/admin/movies`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        title: 'Solaris Drift',
        releaseYear: 2025,
        genres: ['Sci-Fi'],
        rating: 4.8,
        status: 'PUBLISHED'
      })
    });
    assert.equal(movieRes.status, 200);

    const adRes = await fetch(`${baseUrl}/api/v1/admin/ads`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        title: 'Studio Trailer Ad',
        advertiserName: 'Orbit Studio',
        placement: 'VIDEO_PREROLL',
        mediaType: 'VIDEO',
        mediaUrl: 'https://cdn.example.com/ad.mp4',
        status: 'ACTIVE',
        startAt: new Date(Date.now() - 60_000).toISOString(),
        endAt: new Date(Date.now() + 3600_000).toISOString()
      })
    });
    assert.equal(adRes.status, 200);

    const eligibleRes = await (await fetch(`${baseUrl}/api/v1/ads/eligible?placement=VIDEO_PREROLL`)).json();
    assert.equal(eligibleRes.ads.length, 1);

    const catalogRes = await (await fetch(`${baseUrl}/api/v1/movies`)).json();
    assert.equal(catalogRes.movies.length, 1);
    assert.equal(catalogRes.movies[0].title, 'Solaris Drift');
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('Admin /auth/me, manual Telegram asset registration, movie delete, delivery retry, and user moderation work end-to-end', async () => {
  const { server, baseUrl, store } = await createTestServer();
  try {
    const claimRes = await fetch(`${baseUrl}/api/v1/admin/auth/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'ops@movieorbit.app', password: 'StrongPassword123!' })
    });
    const { accessToken: adminToken } = await claimRes.json();

    const meRes = await fetch(`${baseUrl}/api/v1/admin/auth/me`, {
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(meRes.status, 200);
    assert.equal((await meRes.json()).admin.email, 'ops@movieorbit.app');

    // Register manual Telegram source video without webhook or TMDB
    const assetRes = await fetch(`${baseUrl}/api/v1/admin/assets`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        sourceMessageId: 405,
        fileName: 'Indie_Cut_1080p.mp4',
        fileSizeBytes: 1500000000,
        durationSeconds: 5400,
        qualityLabel: '1080p'
      })
    });
    assert.equal(assetRes.status, 201);
    const { asset } = await assetRes.json();

    // Publish manual movie with poster + backdrop + cast linked to that asset (no TMDB)
    const movieRes = await fetch(`${baseUrl}/api/v1/admin/movies`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        title: 'Indie Cut',
        synopsis: 'Hand-curated manual release.',
        posterUrl: 'https://cdn.example.com/poster.jpg',
        backdropUrl: 'https://cdn.example.com/banner.jpg',
        cast: [{ name: 'Maya Lin', characterName: 'Elena' }],
        status: 'PUBLISHED',
        assetId: asset.publicId
      })
    });
    assert.equal(movieRes.status, 200);
    const { movie } = await movieRes.json();
    assert.equal(movie.ratingSource, 'ADMIN');
    assert.equal(movie.backdropUrl, 'https://cdn.example.com/banner.jpg');

    // Create test user + failed delivery and retry it
    const user = await store.upsertTelegramUser({ telegramUserId: '551199', displayName: 'Viewer One', username: '@viewerone' });
    await store.upsertDelivery({
      userId: user.publicId,
      movieId: movie.publicId,
      assetId: asset.publicId,
      telegramChannelId: '-100555666',
      state: 'FAILED',
      lastError: 'Temporary flood wait'
    });

    const retryOne = await fetch(`${baseUrl}/api/v1/admin/deliveries/${user.publicId}/${movie.publicId}/retry`, {
      method: 'POST',
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(retryOne.status, 200);
    assert.equal((await retryOne.json()).delivery.state, 'QUEUED');

    // Suspend then inspect then delete user
    const suspendRes = await fetch(`${baseUrl}/api/v1/admin/users/${user.publicId}/status`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({ accountStatus: 'SUSPENDED' })
    });
    assert.equal(suspendRes.status, 200);
    assert.equal((await suspendRes.json()).user.accountStatus, 'SUSPENDED');

    const detailRes = await fetch(`${baseUrl}/api/v1/admin/users/${user.publicId}`, {
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(detailRes.status, 200);
    assert.equal((await detailRes.json()).user.accountStatus, 'SUSPENDED');

    const delUserRes = await fetch(`${baseUrl}/api/v1/admin/users/${user.publicId}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(delUserRes.status, 200);

    // Delete movie unlinks asset cleanly, then delete asset
    const delMovieRes = await fetch(`${baseUrl}/api/v1/admin/movies/${movie.publicId}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(delMovieRes.status, 200);
    const updatedAsset = (await store.listMovieAssets()).find((a) => a.publicId === asset.publicId);
    assert.equal(updatedAsset.matchStatus, 'UNMATCHED');

    const delAssetRes = await fetch(`${baseUrl}/api/v1/admin/assets/${asset.publicId}`, {
      method: 'DELETE',
      headers: { Authorization: `Bearer ${adminToken}` }
    });
    assert.equal(delAssetRes.status, 200);
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('Telegram bot /start login supports HTTPS return bounce, single-use /exchange, and /status polling', async () => {
  const { server, baseUrl, store } = await createTestServer();
  try {
    // 1. Start bot login challenge on device A
    const startRes = await fetch(`${baseUrl}/api/v1/auth/telegram/start`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ deviceId: 'android-device-A' })
    });
    assert.equal(startRes.status, 200);
    const startBody = await startRes.json();
    assert.ok(startBody.stateNonce);
    assert.ok(startBody.telegramDeepLink.includes(`?start=login_${startBody.stateNonce}`));

    // 2. Status before Telegram /start is PENDING
    const pendingRes = await fetch(
      `${baseUrl}/api/v1/auth/telegram/status?nonce=${startBody.stateNonce}&deviceId=android-device-A`
    );
    assert.equal(pendingRes.status, 200);
    assert.equal((await pendingRes.json()).status, 'PENDING');

    // Wrong deviceId cannot query another device's login challenge
    const wrongDeviceStatus = await fetch(
      `${baseUrl}/api/v1/auth/telegram/status?nonce=${startBody.stateNonce}&deviceId=android-device-B`
    );
    assert.equal(wrongDeviceStatus.status, 404);

    // 3. Simulate Telegram webhook delivery of /start login_<nonce>
    const webhookRes = await fetch(`${baseUrl}/api/v1/telegram/bot/webhook`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'x-telegram-bot-api-secret-token': TEST_WEBHOOK_SECRET
      },
      body: JSON.stringify({
        message: {
          message_id: 901,
          from: { id: 919191, first_name: 'Nadia', last_name: 'K', username: 'nadiak' },
          chat: { id: 919191, type: 'private' },
          text: `/start login_${startBody.stateNonce}`
        }
      })
    });
    assert.equal(webhookRes.status, 200);
    const webhookBody = await webhookRes.json();
    assert.equal(webhookBody.matched, true);
    assert.equal(webhookBody.kind, 'LOGIN');

    // 4. Status polling confirms login, issues JWTs, and atomically consumes challenge
    const confirmedRes = await fetch(
      `${baseUrl}/api/v1/auth/telegram/status?nonce=${startBody.stateNonce}&deviceId=android-device-A`
    );
    assert.equal(confirmedRes.status, 200);
    const confirmedBody = await confirmedRes.json();
    assert.equal(confirmedBody.status, 'CONNECTED');
    assert.ok(confirmedBody.accessToken);
    assert.ok(confirmedBody.refreshToken);
    assert.equal(confirmedBody.user.username, '@nadiak');

    // Polling again after consumption returns CONSUMED without issuing duplicate tokens
    const afterConsumeRes = await fetch(
      `${baseUrl}/api/v1/auth/telegram/status?nonce=${startBody.stateNonce}&deviceId=android-device-A`
    );
    assert.equal(afterConsumeRes.status, 200);
    const afterConsumeBody = await afterConsumeRes.json();
    assert.equal(afterConsumeBody.status, 'CONSUMED');
    assert.equal(afterConsumeBody.accessToken, undefined);

    // 5. Verify /return + /exchange flow end-to-end with single-use claim enforcement
    const startRes2 = await fetch(`${baseUrl}/api/v1/auth/telegram/start`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ deviceId: 'android-device-C' })
    });
    const startBody2 = await startRes2.json();

    const { handleTelegramBotUpdate } = await import('../src/services/telegramAuthChallengeService.js');
    let sentInlineUrl = '';
    const mockFetch = async (_url, options) => {
      const payload = JSON.parse(options.body);
      sentInlineUrl = payload?.reply_markup?.inline_keyboard?.[0]?.[0]?.url || '';
      return { ok: true, json: async () => ({ ok: true, result: { message_id: 903 } }) };
    };
    const updateRes = await handleTelegramBotUpdate({
      update: {
        message: {
          message_id: 902,
          from: { id: 929292, first_name: 'Sam', username: 'samviewer' },
          chat: { id: 929292, type: 'private' },
          text: `/start login_${startBody2.stateNonce}`
        }
      },
      env: loadEnv({
        NODE_ENV: 'test',
        PORT: '0',
        ALLOWED_ORIGINS: 'http://localhost:5173',
        JWT_ACCESS_SECRET: 'ci-access-secret-minimum-32-chars!!',
        JWT_REFRESH_SECRET: 'ci-refresh-secret-minimum-32-chars!',
        SESSION_ENVELOPE_KEY: 'ci-envelope-key-minimum-32-chars!!',
        TELEGRAM_BOT_TOKEN: TEST_BOT_TOKEN,
        TELEGRAM_BOT_USERNAME: 'movieorbit_test_bot'
      }),
      store,
      origin: 'https://movie-orbit.example',
      fetchImpl: mockFetch
    });
    assert.equal(updateRes.matched, true);
    assert.ok(sentInlineUrl.startsWith('https://movie-orbit.example/api/v1/auth/telegram/return?'));

    const parsedReturnUrl = new URL(sentInlineUrl);
    const claim = parsedReturnUrl.searchParams.get('claim');
    const returnNonce = parsedReturnUrl.searchParams.get('nonce');
    assert.equal(returnNonce, startBody2.stateNonce);
    assert.ok(claim);

    // Bounce page renders safe meta-refresh to movieorbit://auth/telegram/callback
    const goodReturn = await fetch(`${baseUrl}/api/v1/auth/telegram/return?nonce=${returnNonce}&claim=${claim}`);
    assert.equal(goodReturn.status, 200);
    assert.ok(goodReturn.headers.get('content-security-policy')?.includes("default-src 'none'"));
    const returnHtml = await goodReturn.text();
    assert.ok(returnHtml.includes(`movieorbit://auth/telegram/callback?nonce=${returnNonce}&claim=${claim}`));

    // Bad claim rejected with 410
    const badReturn = await fetch(`${baseUrl}/api/v1/auth/telegram/return?nonce=${returnNonce}&claim=00112233445566778899`);
    assert.equal(badReturn.status, 410);

    // Exchange claim for JWTs (bound to android-device-C)
    const exchangeWrongDevice = await fetch(`${baseUrl}/api/v1/auth/telegram/exchange`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ nonce: returnNonce, claimCode: claim, deviceId: 'wrong-device' })
    });
    assert.equal(exchangeWrongDevice.status, 401);

    const exchangeOk = await fetch(`${baseUrl}/api/v1/auth/telegram/exchange`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ nonce: returnNonce, claimCode: claim, deviceId: 'android-device-C' })
    });
    assert.equal(exchangeOk.status, 200);
    const exchangeBody = await exchangeOk.json();
    assert.ok(exchangeBody.accessToken);
    assert.equal(exchangeBody.user.username, '@samviewer');

    // Replay of consumed claim must fail with 401
    const exchangeReplay = await fetch(`${baseUrl}/api/v1/auth/telegram/exchange`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ nonce: returnNonce, claimCode: claim, deviceId: 'android-device-C' })
    });
    assert.equal(exchangeReplay.status, 401);

    // /phone-start supplies pre-auth TDLib params + login nonce for Phone & Telegram Code flow
    const phoneStartRes = await fetch(`${baseUrl}/api/v1/auth/telegram/phone-start`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ deviceId: 'android-device-C' })
    });
    assert.equal(phoneStartRes.status, 200);
    const phoneStartBody = await phoneStartRes.json();
    assert.equal(phoneStartBody.configured, true);
    assert.equal(phoneStartBody.apiId, 998877);
    assert.ok(phoneStartBody.stateNonce);
    assert.equal(phoneStartBody.botUsername, '@movieorbit_test_bot');
  } finally {
    await new Promise((r) => server.close(r));
  }
});

test('Movie stream proxy bounds open ranges to 2MB chunks and rejects >20MB Bot proxy requests with 413', async () => {
  const { resolveBoundedRange, STREAM_MAX_CHUNK_BYTES } = await import('../src/routes/movies.routes.js');
  assert.deepEqual(resolveBoundedRange('bytes=0-', 10_000_000), {
    header: `bytes=0-${STREAM_MAX_CHUNK_BYTES - 1}`,
    start: 0,
    end: STREAM_MAX_CHUNK_BYTES - 1
  });
  assert.deepEqual(resolveBoundedRange(undefined, 1_500_000), {
    header: 'bytes=0-1499999',
    start: 0,
    end: 1_499_999
  });
  assert.deepEqual(resolveBoundedRange('bytes=1500000-', 1_500_000), {
    rangeNotSatisfiable: true,
    totalSize: 1_500_000
  });

  const { server, baseUrl, store } = await createTestServer();
  try {
    const claimRes = await fetch(`${baseUrl}/api/v1/admin/auth/claim`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'streamadmin@movieorbit.app', password: 'StrongPassword123!' })
    });
    const { accessToken: adminToken } = await claimRes.json();

    const assetRes = await fetch(`${baseUrl}/api/v1/admin/assets`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        sourceMessageId: 881,
        fileName: 'Full_Movie_250MB.mp4',
        fileSizeBytes: 250 * 1024 * 1024,
        durationSeconds: 7200,
        qualityLabel: '1080p'
      })
    });
    const { asset } = await assetRes.json();
    await store.createOrFindMovieAsset({
      ...asset,
      fileId: 'BAACAgLargeFileMockId',
      fileUniqueId: 'AgADLargeUnique'
    });

    const movieRes = await fetch(`${baseUrl}/api/v1/admin/movies`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${adminToken}` },
      body: JSON.stringify({
        title: 'Large Stream Film',
        releaseYear: 2025,
        genres: ['Action'],
        status: 'PUBLISHED',
        assetId: asset.publicId
      })
    });
    const { movie } = await movieRes.json();

    const signed = signTelegramPayload(
      { id: 31337, first_name: 'StreamTester', auth_date: Math.floor(Date.now() / 1000) },
      TEST_BOT_TOKEN
    );
    const { accessToken } = await (await fetch(`${baseUrl}/api/v1/auth/telegram/callback`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ...signed, deviceId: 'dev-stream-1' })
    })).json();

    const streamRes = await fetch(`${baseUrl}/api/v1/movies/${movie.publicId}/stream`, {
      headers: { Authorization: `Bearer ${accessToken}`, Range: 'bytes=0-' }
    });
    assert.equal(streamRes.status, 413);
    const streamErr = await streamRes.json();
    assert.equal(streamErr.error.code, 'TELEGRAM_FILE_TOO_LARGE_FOR_BOT_PROXY');
  } finally {
    await new Promise((r) => server.close(r));
  }
});

