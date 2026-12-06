import crypto from 'node:crypto';
import { logInfo, logWarn } from '../middleware/requestLogger.js';

let cachedAccessToken = '';
let cachedTokenExpiryMs = 0;

function base64UrlEncode(input) {
  return Buffer.from(input)
    .toString('base64')
    .replace(/=/g, '')
    .replace(/\+/g, '-')
    .replace(/\//g, '_');
}

function parseServiceAccount(env) {
  try {
    let raw = env.fcmServiceAccountJson || '';
    if (!raw && env.fcmServiceAccountJsonBase64) {
      raw = Buffer.from(env.fcmServiceAccountJsonBase64, 'base64').toString('utf8');
    }
    if (!raw || raw.trim() === '{}' || !raw.includes('private_key')) {
      return null;
    }
    const parsed = JSON.parse(raw);
    if (!parsed.client_email || !parsed.private_key) return null;
    return parsed;
  } catch {
    return null;
  }
}

async function getFcmAccessToken(serviceAccount) {
  const now = Date.now();
  if (cachedAccessToken && now < cachedTokenExpiryMs - 60_000) {
    return cachedAccessToken;
  }

  const iat = Math.floor(now / 1000);
  const exp = iat + 3600;
  const header = base64UrlEncode(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claimSet = base64UrlEncode(
    JSON.stringify({
      iss: serviceAccount.client_email,
      scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: serviceAccount.token_uri || 'https://oauth2.googleapis.com/token',
      iat,
      exp
    })
  );

  const unsignedJwt = `${header}.${claimSet}`;
  const signer = crypto.createSign('RSA-SHA256');
  signer.update(unsignedJwt);
  signer.end();
  const signature = base64UrlEncode(signer.sign(serviceAccount.private_key));
  const assertion = `${unsignedJwt}.${signature}`;

  const tokenEndpoint = serviceAccount.token_uri || 'https://oauth2.googleapis.com/token';
  const res = await fetch(tokenEndpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion
    })
  });

  if (!res.ok) {
    const errText = await res.text().catch(() => '');
    throw new Error(`OAuth token exchange failed (${res.status}): ${errText.slice(0, 160)}`);
  }

  const json = await res.json();
  cachedAccessToken = json.access_token || '';
  cachedTokenExpiryMs = now + (Number(json.expires_in || 3600) * 1000);
  return cachedAccessToken;
}

function channelIdForKind(kind) {
  switch (kind) {
    case 'NEW_MOVIE':
      return 'movieorbit_new_movies';
    case 'DOWNLOAD_COMPLETE':
      return 'movieorbit_download_alerts';
    case 'TELEGRAM_ACCOUNT':
      return 'movieorbit_account';
    default:
      return 'movieorbit_updates';
  }
}

function resolveDeepLink(kind, targetMovieId, targetRoute) {
  if (targetMovieId) return `movieorbit://movie/${targetMovieId}`;
  if (targetRoute && targetRoute.startsWith('movieorbit://')) return targetRoute;
  switch (kind) {
    case 'DOWNLOAD_COMPLETE':
      return 'movieorbit://downloads';
    case 'TELEGRAM_ACCOUNT':
      return 'movieorbit://telegram';
    case 'FAVORITE_UPDATE':
      return 'movieorbit://favorites';
    default:
      return 'movieorbit://notifications';
  }
}

async function sendFcmV1Message({ projectId, accessToken, message }) {
  const endpoint = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(projectId)}/messages:send`;
  const res = await fetch(endpoint, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json'
    },
    body: JSON.stringify({ message })
  });
  const body = await res.json().catch(() => ({}));
  return { ok: res.ok, status: res.status, body };
}

function buildFcmPayload({ targetField, notificationId, title, body, kind, targetMovieId, targetRoute, imageUrl }) {
  const deepLink = resolveDeepLink(kind, targetMovieId, targetRoute);
  const data = {
    notificationId: String(notificationId || ''),
    title: String(title || ''),
    body: String(body || ''),
    kind: String(kind || 'NEW_MOVIE'),
    targetMovieId: String(targetMovieId || ''),
    targetRoute: deepLink,
    imageUrl: String(imageUrl || '')
  };

  return {
    ...targetField,
    notification: {
      title: String(title || 'MovieOrbit Update'),
      body: String(body || ''),
      ...(imageUrl ? { image: String(imageUrl) } : {})
    },
    data,
    android: {
      priority: 'HIGH',
      notification: {
        channel_id: channelIdForKind(kind),
        color: '#FF3D00',
        click_action: 'android.intent.action.VIEW'
      }
    }
  };
}

/**
 * Push notification dispatcher: stores persistent in-app notification row and dispatches
 * real FCM HTTP v1 push notifications when Firebase service account credentials are configured.
 */
export async function dispatchPushNotification({
  store,
  env,
  userId,
  title,
  body,
  kind = 'NEW_MOVIE',
  targetMovieId = '',
  targetRoute = '',
  imageUrl = ''
}) {
  const resolvedRoute = resolveDeepLink(kind, targetMovieId, targetRoute);
  const notif = await store.createNotification({
    userId,
    title,
    body,
    kind,
    targetMovieId,
    targetRoute: resolvedRoute,
    isRead: false
  });

  const prefs = await store.getPreferences(userId);
  if (prefs.notificationsEnabled === false) {
    return { notification: notif, fcmDispatched: false, reason: 'USER_OPTED_OUT' };
  }

  const devices = await store.listUserDevices(userId);
  const fcmTokens = devices.map((d) => d.fcmToken).filter(Boolean);
  const serviceAccount = parseServiceAccount(env);
  const projectId = env.fcmProjectId || serviceAccount?.project_id || '';

  if (!projectId || fcmTokens.length === 0) {
    return {
      notification: notif,
      fcmDispatched: false,
      reason: !projectId ? 'FCM_NOT_CONFIGURED' : 'NO_DEVICE_TOKENS'
    };
  }

  if (!serviceAccount) {
    logInfo('fcm_dispatch_prepared_without_sa', {
      projectId,
      tokenCount: fcmTokens.length,
      kind,
      targetMovieId
    });
    return { notification: notif, fcmDispatched: false, reason: 'FCM_SERVICE_ACCOUNT_MISSING', tokenCount: fcmTokens.length };
  }

  try {
    const accessToken = await getFcmAccessToken(serviceAccount);
    let sentCount = 0;
    for (const token of fcmTokens) {
      const msg = buildFcmPayload({
        targetField: { token },
        notificationId: notif.publicId,
        title,
        body,
        kind,
        targetMovieId,
        targetRoute: resolvedRoute,
        imageUrl
      });
      const result = await sendFcmV1Message({ projectId, accessToken, message: msg });
      if (result.ok) {
        sentCount += 1;
      } else {
        logWarn('fcm_token_send_failed', { status: result.status, kind, targetMovieId });
      }
    }
    return { notification: notif, fcmDispatched: sentCount > 0, tokenCount: sentCount };
  } catch (err) {
    logWarn('fcm_dispatch_error', { error: err?.message || 'FCM send error' });
    return { notification: notif, fcmDispatched: false, reason: 'FCM_SEND_FAILED' };
  }
}

/**
 * Broadcasts a notification to an FCM topic (e.g. 'movieorbit_new_movies' or 'movieorbit_all')
 * when service account credentials are present.
 */
export async function dispatchTopicPushNotification({
  env,
  topic = 'movieorbit_all',
  notificationId = '',
  title,
  body,
  kind = 'ANNOUNCEMENT',
  targetMovieId = '',
  targetRoute = '',
  imageUrl = ''
}) {
  const serviceAccount = parseServiceAccount(env);
  const projectId = env.fcmProjectId || serviceAccount?.project_id || '';
  if (!projectId || !serviceAccount) {
    return { dispatched: false, reason: !projectId ? 'FCM_NOT_CONFIGURED' : 'FCM_SERVICE_ACCOUNT_MISSING' };
  }

  try {
    const accessToken = await getFcmAccessToken(serviceAccount);
    const msg = buildFcmPayload({
      targetField: { topic },
      notificationId: notificationId || `topic_${Date.now()}`,
      title,
      body,
      kind,
      targetMovieId,
      targetRoute,
      imageUrl
    });
    const result = await sendFcmV1Message({ projectId, accessToken, message: msg });
    return { dispatched: result.ok, status: result.status };
  } catch (err) {
    logWarn('fcm_topic_dispatch_error', { topic, error: err?.message || 'Topic dispatch error' });
    return { dispatched: false, reason: 'FCM_SEND_FAILED' };
  }
}

/**
 * Automatically alerts all registered users when a new movie is published on MovieOrbit.
 */
export async function notifyAllUsersOfNewMovie({ env, store, movie }) {
  if (!movie || !movie.publicId) return { notifiedUsers: 0 };
  const title = `New on MovieOrbit: ${movie.title}`;
  const body = movie.synopsis
    ? movie.synopsis.slice(0, 140)
    : `${movie.title} (${movie.releaseYear || 2025}) is now available to stream or download.`;
  const imageUrl = movie.posterUrl || movie.backdropUrl || '';

  const users = await store.listUsers();
  let notifiedUsers = 0;
  for (const user of users) {
    try {
      await dispatchPushNotification({
        store,
        env,
        userId: user.publicId,
        title,
        body,
        kind: 'NEW_MOVIE',
        targetMovieId: movie.publicId,
        targetRoute: `movieorbit://movie/${movie.publicId}`,
        imageUrl
      });
      notifiedUsers += 1;
    } catch {
      // Non-blocking per-user dispatch
    }
  }

  await dispatchTopicPushNotification({
    env,
    topic: 'movieorbit_new_movies',
    notificationId: `movie_pub_${movie.publicId}`,
    title,
    body,
    kind: 'NEW_MOVIE',
    targetMovieId: movie.publicId,
    targetRoute: `movieorbit://movie/${movie.publicId}`,
    imageUrl
  });

  return { notifiedUsers };
}
