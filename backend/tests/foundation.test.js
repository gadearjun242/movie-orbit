import assert from 'node:assert/strict';
import http from 'node:http';
import test from 'node:test';
import { createApp } from '../src/app.js';
import { loadEnv } from '../src/config/env.js';
import { COLLECTION_INDEXES } from '../src/db/indexes.js';
import { redactSensitive } from '../src/middleware/requestLogger.js';

function startTestServer(envOverrides = {}) {
  const env = loadEnv({
    NODE_ENV: 'test',
    PORT: '0',
    ALLOWED_ORIGINS: 'http://localhost:5173',
    ...envOverrides
  });
  const app = createApp(env);
  return new Promise((resolve) => {
    const server = http.createServer(app);
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address();
      resolve({ server, baseUrl: `http://127.0.0.1:${addr.port}` });
    });
  });
}

test('loadEnv enforces required secrets in production', () => {
  assert.throws(
    () => loadEnv({ NODE_ENV: 'production' }),
    /Missing required production environment variables/
  );
});

test('redactSensitive masks tokens, hashes, and Telegram codes', () => {
  const redacted = redactSensitive({
    authorization: 'Bearer secret',
    telegram_api_hash: 'abc123',
    phoneCode: '99881',
    nested: { bot_token: 'xyz', title: 'Solaris Drift' }
  });
  assert.equal(redacted.authorization, '[REDACTED]');
  assert.equal(redacted.telegram_api_hash, '[REDACTED]');
  assert.equal(redacted.phoneCode, '[REDACTED]');
  assert.equal(redacted.nested.bot_token, '[REDACTED]');
  assert.equal(redacted.nested.title, 'Solaris Drift');
});

test('MongoDB index definitions cover all core collections', () => {
  const required = [
    'users',
    'telegram_channels',
    'telegram_pairing_challenges',
    'movies',
    'movie_assets',
    'user_movie_deliveries',
    'favorites',
    'watch_progress',
    'analytics_events',
    'ad_campaigns'
  ];
  for (const name of required) {
    assert.ok(Array.isArray(COLLECTION_INDEXES[name]), `Missing index spec for ${name}`);
  }
});

test('GET /health, /ready, and /api/v1/system/capabilities respond safely without leaking secrets', async () => {
  const { server, baseUrl } = await startTestServer({
    TELEGRAM_API_ID: '123456',
    TELEGRAM_API_HASH: 'super-secret-hash'
  });

  try {
    const healthRes = await fetch(`${baseUrl}/health`);
    assert.equal(healthRes.status, 200);
    assert.ok(healthRes.headers.get('x-request-id'));
    assert.ok(healthRes.headers.get('x-content-type-options'));

    const readyRes = await fetch(`${baseUrl}/ready`);
    assert.equal(readyRes.status, 200);
    const readyBody = await readyRes.json();
    assert.equal(readyBody.database.engine, 'mongodb');
    assert.equal(readyBody.integrations.telegramMtprotoBackendOnly, true);

    const capRes = await fetch(`${baseUrl}/api/v1/system/capabilities`);
    assert.equal(capRes.status, 200);
    const capText = await capRes.text();
    assert.equal(capText.includes('super-secret-hash'), false);
    assert.equal(capText.includes('123456'), false);

    const badHandshake = await fetch(`${baseUrl}/api/v1/system/handshake`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({})
    });
    assert.equal(badHandshake.status, 400);
    const errBody = await badHandshake.json();
    assert.equal(errBody.error.code, 'VALIDATION_ERROR');
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
