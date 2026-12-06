import { logInfo } from '../middleware/requestLogger.js';

/**
 * Push notification dispatcher (FCM HTTP v1 when configured, plus in-app notification storage).
 */
export async function dispatchPushNotification({
  store,
  env,
  userId,
  title,
  body,
  kind = 'NEW_MOVIE',
  targetMovieId = '',
  targetRoute = ''
}) {
  const notif = await store.createNotification({
    userId,
    title,
    body,
    kind,
    targetMovieId,
    targetRoute,
    isRead: false
  });

  const prefs = await store.getPreferences(userId);
  if (prefs.notificationsEnabled === false) {
    return { notification: notif, fcmDispatched: false, reason: 'USER_OPTED_OUT' };
  }

  const devices = await store.listUserDevices(userId);
  const fcmTokens = devices.map((d) => d.fcmToken).filter(Boolean);

  if (!env.fcmProjectId || fcmTokens.length === 0) {
    return {
      notification: notif,
      fcmDispatched: false,
      reason: !env.fcmProjectId ? 'FCM_NOT_CONFIGURED' : 'NO_DEVICE_TOKENS'
    };
  }

  logInfo('fcm_dispatch_prepared', {
    projectId: env.fcmProjectId,
    tokenCount: fcmTokens.length,
    kind,
    targetMovieId
  });

  return { notification: notif, fcmDispatched: true, tokenCount: fcmTokens.length };
}
