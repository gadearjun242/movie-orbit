import { randomTokenId, sha256Hex } from '../security/tokens.js';
import { callTelegramBotApi } from './telegramBotService.js';

export function resolvePublicOrigin(req, env) {
  const configured = env?.apiBaseUrl ? String(env.apiBaseUrl).replace(/\/api\/v1\/?$/, '') : '';
  const forwardedProto = req?.headers?.['x-forwarded-proto'];
  const forwardedHost = req?.headers?.['x-forwarded-host'] || req?.headers?.host;

  if (forwardedHost && /^[a-z0-9.-]+(:\d+)?$/i.test(String(forwardedHost))) {
    const proto = forwardedProto === 'http' || forwardedProto === 'https'
      ? forwardedProto
      : String(forwardedHost).startsWith('localhost') || String(forwardedHost).startsWith('127.0.0.1')
        ? 'http'
        : 'https';
    return `${proto}://${forwardedHost}`;
  }
  if (configured) {
    return configured.replace(/\/+$/, '');
  }
  return `http://localhost:${env?.port || 3000}`;
}

export function extractStartArgument(text) {
  if (typeof text !== 'string') return '';
  const trimmed = text.trim();
  const match = trimmed.match(/^\/start(?:@[A-Za-z0-9_]+)?(?:\s+([A-Za-z0-9_-]+))?$/i);
  return match?.[1] ? match[1].trim() : '';
}

export async function handleTelegramBotUpdate({ update, env, store, origin, fetchImpl = fetch }) {
  const message = update?.message || update?.edited_message;
  if (message?.text) {
    const startArg = extractStartArgument(message.text);
    if (startArg) {
      if (startArg.startsWith('login_')) {
        const nonce = startArg.slice('login_'.length).trim();
        if (nonce) {
          const nonceHash = sha256Hex(nonce);
          const challenge = await store.findPairingChallengeByNonceHash(nonceHash);
          if (
            challenge &&
            (challenge.kind === 'LOGIN' || String(challenge.userId || '').startsWith('anon_')) &&
            challenge.status === 'PENDING' &&
            new Date(challenge.expiresAt).getTime() >= Date.now()
          ) {
            const from = message.from || {};
            const tgUserId = String(from.id || message.chat?.id || '');
            if (tgUserId) {
              const claimCode = randomTokenId(20);
              const claimCodeHash = sha256Hex(claimCode);
              const chatId = String(message.chat?.id || tgUserId);
              await store.updatePairingChallenge(nonceHash, {
                status: 'CONFIRMED',
                claimCodeHash,
                telegramUser: {
                  id: tgUserId,
                  firstName: from.first_name || 'Telegram',
                  lastName: from.last_name || '',
                  username: from.username || '',
                  chatId
                }
              });

              const returnUrl = `${origin}/api/v1/auth/telegram/return?nonce=${encodeURIComponent(nonce)}&claim=${encodeURIComponent(claimCode)}`;
              if (env.telegramBotToken && /^https:\/\//i.test(returnUrl)) {
                await callTelegramBotApi(
                  'sendMessage',
                  {
                    chat_id: chatId,
                    text: 'MovieOrbit sign-in confirmed! Tap below to return to the MovieOrbit app, or switch back directly.',
                    reply_markup: {
                      inline_keyboard: [[{ text: 'Return to MovieOrbit', url: returnUrl }]]
                    }
                  },
                  env,
                  fetchImpl
                ).catch(() => {});
              } else if (env.telegramBotToken) {
                await callTelegramBotApi(
                  'sendMessage',
                  {
                    chat_id: chatId,
                    text: 'MovieOrbit sign-in confirmed! Switch back to the MovieOrbit app to continue.'
                  },
                  env,
                  fetchImpl
                ).catch(() => {});
              }

              return { matched: true, kind: 'LOGIN', status: 'CONFIRMED' };
            }
          }
        }
      } else {
        const nonceHash = sha256Hex(startArg);
        const challenge = await store.findPairingChallengeByNonceHash(nonceHash);
        if (challenge && challenge.status === 'PENDING' && new Date(challenge.expiresAt).getTime() >= Date.now()) {
          await store.updatePairingChallenge(nonceHash, { status: 'QR_APPROVED' });
          await store.upsertTelegramChannel(challenge.userId, { status: 'VERIFYING_NONCE' });

          const chatId = message.chat?.id;
          if (env.telegramBotToken && chatId) {
            await callTelegramBotApi(
              'sendMessage',
              {
                chat_id: String(chatId),
                text: 'Approval received! Create your private channel "MovieOrbit — My Movies", add this bot as an administrator with Post Messages permission, then return to MovieOrbit.'
              },
              env,
              fetchImpl
            ).catch(() => {});
          }
          return { matched: true, kind: 'PAIRING', status: 'QR_APPROVED' };
        }
      }
    }
  }

  return { matched: false };
}

export async function syncBotStartUpdatesIfNeeded({ env, store, origin, fetchImpl = fetch }) {
  if (!env.telegramBotToken) {
    return { skipped: true };
  }

  let updates = [];
  try {
    updates = await callTelegramBotApi(
      'getUpdates',
      { limit: 50, timeout: 0, allowed_updates: ['message', 'edited_message', 'my_chat_member', 'channel_post'] },
      env,
      fetchImpl
    );
  } catch (err) {
    if (String(err.message || '').toLowerCase().includes('webhook')) {
      return { webhookActive: true };
    }
    return { error: err.message };
  }

  let matchedCount = 0;
  for (const update of Array.isArray(updates) ? updates : []) {
    const res = await handleTelegramBotUpdate({ update, env, store, origin, fetchImpl });
    if (res.matched) matchedCount += 1;
  }

  return { synced: true, matchedCount };
}
