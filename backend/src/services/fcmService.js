import crypto from 'node:crypto';
import { logInfo, logWarn } from '../middleware/requestLogger.js';
import { computeScoredRecommendations, pickContinueWatchingPrompt } from './recommendationService.js';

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
    imageUrl: imageUrl || '',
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
 * Interpolates dynamic notification template tokens for a target user & optional movie.
 */
export function renderDynamicNotificationText(template = '', { user = null, movie = null, genre = '' } = {}) {
  const fullName = (user?.displayName || 'MovieOrbit Viewer').trim();
  const firstName = fullName.split(/\s+/)[0] || 'Viewer';
  const movieTitle = movie?.title || 'this film';
  const movieYear = movie?.releaseYear ? String(movie.releaseYear) : '';
  const genreLabel = genre || (movie?.genres && movie.genres[0]) || 'Cinema';

  return String(template || '')
    .replace(/\{\{\s*displayName\s*\}\}/gi, fullName)
    .replace(/\{\{\s*firstName\s*\}\}/gi, firstName)
    .replace(/\{\{\s*movieTitle\s*\}\}/gi, movieTitle)
    .replace(/\{\{\s*movieYear\s*\}\}/gi, movieYear)
    .replace(/\{\{\s*genre\s*\}\}/gi, genreLabel)
    .trim();
}

/**
 * Automatically alerts registered users when a new movie is published on MovieOrbit,
 * personalizing the alert copy whenever the movie matches their interests or watch history.
 */
export async function notifyAllUsersOfNewMovie({ env, store, movie }) {
  if (!movie || !movie.publicId) return { notifiedUsers: 0, personalizedMatches: 0, fcmSentCount: 0 };
  const defaultTitle = `New on MovieOrbit: ${movie.title}`;
  const defaultBody = movie.synopsis
    ? movie.synopsis.slice(0, 140)
    : `${movie.title} (${movie.releaseYear || 2025}) is now available to stream or download.`;
  const imageUrl = movie.posterUrl || movie.backdropUrl || '';
  const movieGenres = new Set((movie.genres || []).map((g) => String(g)));

  const [users, allPrefs, allMovies, allFavorites, allProgress] = await Promise.all([
    store.listUsers(),
    store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([]),
    store.listMovies({ status: 'PUBLISHED' }),
    store.listAllFavorites ? store.listAllFavorites() : Promise.resolve([]),
    store.listAllWatchProgress ? store.listAllWatchProgress() : Promise.resolve([])
  ]);

  const prefByUser = new Map(allPrefs.map((p) => [p.userId, p]));
  const movieById = new Map(allMovies.map((m) => [m.publicId, m]));
  const historyGenresByUser = new Map();

  for (const fav of allFavorites) {
    const favMovie = movieById.get(fav.movieId);
    if (!favMovie) continue;
    const set = historyGenresByUser.get(fav.userId) || new Set();
    (favMovie.genres || []).forEach((g) => set.add(g));
    historyGenresByUser.set(fav.userId, set);
  }
  for (const prog of allProgress) {
    const watchedMovie = movieById.get(prog.movieId);
    if (!watchedMovie) continue;
    const set = historyGenresByUser.get(prog.userId) || new Set();
    (watchedMovie.genres || []).forEach((g) => set.add(g));
    historyGenresByUser.set(prog.userId, set);
  }

  let notifiedUsers = 0;
  let personalizedMatches = 0;
  let fcmSentCount = 0;

  for (const user of users) {
    if (user.accountStatus === 'SUSPENDED' || user.accountStatus === 'DELETED') continue;
    const prefs = prefByUser.get(user.publicId) || {};
    const usePersonalization = prefs.recommendationsConsent !== false;
    const matchedPrefGenres = usePersonalization
      ? (prefs.favoriteGenres || []).filter((g) => movieGenres.has(g))
      : [];
    const userHistorySet = historyGenresByUser.get(user.publicId) || new Set();
    const matchedHistoryGenres = usePersonalization
      ? Array.from(movieGenres).filter((g) => userHistorySet.has(g))
      : [];
    const languageMatched = usePersonalization && (prefs.preferredLanguages || []).includes(movie.language);

    let title = defaultTitle;
    let body = defaultBody;
    const primaryMatchedGenre = matchedPrefGenres[0] || matchedHistoryGenres[0] || '';
    if (primaryMatchedGenre) {
      title = `New ${primaryMatchedGenre} Pick: ${movie.title}`;
      body = `Matches your ${primaryMatchedGenre} taste — ${defaultBody}`;
      personalizedMatches += 1;
    } else if (languageMatched && movie.language) {
      title = `New ${movie.language} Release: ${movie.title}`;
      body = `Selected for your ${movie.language} preference — ${defaultBody}`;
      personalizedMatches += 1;
    }

    try {
      const result = await dispatchPushNotification({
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
      if (result.fcmDispatched) fcmSentCount += 1;
    } catch {
      // Non-blocking per-user dispatch
    }
  }

  await dispatchTopicPushNotification({
    env,
    topic: 'movieorbit_new_movies',
    notificationId: `movie_pub_${movie.publicId}`,
    title: defaultTitle,
    body: defaultBody,
    kind: 'NEW_MOVIE',
    targetMovieId: movie.publicId,
    targetRoute: `movieorbit://movie/${movie.publicId}`,
    imageUrl
  });

  return { notifiedUsers, personalizedMatches, fcmSentCount };
}

/**
 * Generates and optionally dispatches personalized RECOMMENDATION push notifications
 * based on each user's favorite genres, preferred languages, favorites, and watch history.
 */
export async function dispatchPersonalizedRecommendationNotifications({
  env,
  store,
  dryRun = false,
  cooldownDays = 7,
  includeContinueWatching = true,
  maxUsers = 200
}) {
  const [users, movies, allPrefs, allFavorites, allProgress, recentNotifs] = await Promise.all([
    store.listUsers(),
    store.listMovies({ status: 'PUBLISHED' }),
    store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([]),
    store.listAllFavorites ? store.listAllFavorites() : Promise.resolve([]),
    store.listAllWatchProgress ? store.listAllWatchProgress() : Promise.resolve([]),
    store.listNotificationHistory ? store.listNotificationHistory({ limit: 500 }) : Promise.resolve([])
  ]);

  if (movies.length === 0) {
    return { eligibleUsers: 0, matchedUsers: 0, sent: 0, fcmDispatched: 0, previews: [] };
  }

  const prefByUser = new Map(allPrefs.map((p) => [p.userId, p]));
  const favsByUser = new Map();
  for (const fav of allFavorites) {
    const arr = favsByUser.get(fav.userId) || [];
    arr.push(fav);
    favsByUser.set(fav.userId, arr);
  }
  const progByUser = new Map();
  for (const prog of allProgress) {
    const arr = progByUser.get(prog.userId) || [];
    arr.push(prog);
    progByUser.set(prog.userId, arr);
  }

  const cooldownMs = Math.max(0, Number(cooldownDays) || 0) * 24 * 60 * 60 * 1000;
  const cutoffTs = Date.now() - cooldownMs;
  const recentlyNotifiedMovieIdsByUser = new Map();
  for (const n of recentNotifs) {
    if (!n.userId || !n.targetMovieId) continue;
    const createdTs = new Date(n.createdAt || 0).getTime();
    if (cooldownMs > 0 && createdTs >= cutoffTs) {
      const set = recentlyNotifiedMovieIdsByUser.get(n.userId) || new Set();
      set.add(n.targetMovieId);
      recentlyNotifiedMovieIdsByUser.set(n.userId, set);
    }
  }

  let eligibleUsers = 0;
  let matchedUsers = 0;
  let sent = 0;
  let fcmDispatched = 0;
  const previews = [];

  const targetSlice = users.filter((u) => u.accountStatus === 'ACTIVE').slice(0, Math.max(1, maxUsers));

  for (const user of targetSlice) {
    const prefs = prefByUser.get(user.publicId) || {
      notificationsEnabled: true,
      recommendationsConsent: true,
      favoriteGenres: [],
      preferredLanguages: [],
      dismissedMovieIds: []
    };
    if (prefs.notificationsEnabled === false || prefs.recommendationsConsent === false) continue;
    eligibleUsers += 1;

    const userFavs = favsByUser.get(user.publicId) || [];
    const userProg = progByUser.get(user.publicId) || [];
    const recentMovieIds = recentlyNotifiedMovieIdsByUser.get(user.publicId) || new Set();

    const ranked = computeScoredRecommendations({
      movies,
      preferences: prefs,
      favorites: userFavs,
      watchProgress: userProg,
      limit: 10
    });

    const freshPick = ranked.find((item) => !item.alreadyWatched && !recentMovieIds.has(item.movie.publicId));
    const continueNudge = !freshPick && includeContinueWatching
      ? pickContinueWatchingPrompt({ movies, watchProgress: userProg })
      : null;

    let chosenMovie = null;
    let title = '';
    let body = '';
    let reason = '';
    let targetRoute = '';

    if (freshPick) {
      chosenMovie = freshPick.movie;
      reason = freshPick.reason;
      const firstName = (user.displayName || 'Viewer').trim().split(/\s+/)[0] || 'Viewer';
      title = `Picked for ${firstName}: ${chosenMovie.title}`;
      body = `${freshPick.reason}. Stream or download anytime in MovieOrbit.`;
      targetRoute = `movieorbit://movie/${chosenMovie.publicId}`;
    } else if (continueNudge && !recentMovieIds.has(continueNudge.movie.publicId)) {
      chosenMovie = continueNudge.movie;
      reason = `Resume from ${continueNudge.progressPercent}% watched`;
      title = `Continue watching ${chosenMovie.title}`;
      body = `You're ${continueNudge.progressPercent}% through ${chosenMovie.title}. Jump right back in!`;
      targetRoute = `movieorbit://movie/${chosenMovie.publicId}`;
    } else {
      continue;
    }

    matchedUsers += 1;
    if (previews.length < 15) {
      previews.push({
        userId: user.publicId,
        displayName: user.displayName,
        movieId: chosenMovie.publicId,
        movieTitle: chosenMovie.title,
        title,
        body,
        reason
      });
    }

    if (!dryRun) {
      const dispatchRes = await dispatchPushNotification({
        store,
        env,
        userId: user.publicId,
        title,
        body,
        kind: 'RECOMMENDATION',
        targetMovieId: chosenMovie.publicId,
        targetRoute,
        imageUrl: chosenMovie.posterUrl || chosenMovie.backdropUrl || ''
      });
      sent += 1;
      if (dispatchRes.fcmDispatched) fcmDispatched += 1;
    }
  }

  return {
    dryRun: Boolean(dryRun),
    eligibleUsers,
    matchedUsers,
    sent,
    fcmDispatched,
    previews
  };
}

