import { Router } from 'express';
import { z } from 'zod';
import { requireUserAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/errorHandler.js';

const ProgressSchema = z.object({
  positionMs: z.number().min(0),
  durationMs: z.number().min(0),
  completed: z.boolean().optional(),
  clientUpdatedAt: z.string().datetime().optional()
});

const PreferencesSchema = z.object({
  favoriteGenres: z.array(z.string().max(40)).max(20).optional(),
  preferredLanguages: z.array(z.string().max(40)).max(20).optional(),
  dismissedMovieIds: z.array(z.string().max(64)).max(200).optional(),
  playbackQuality: z.string().max(32).optional(),
  wifiOnlyDownloads: z.boolean().optional(),
  notificationsEnabled: z.boolean().optional(),
  recommendationsConsent: z.boolean().optional(),
  analyticsConsent: z.boolean().optional(),
  appLanguage: z.string().max(32).optional(),
  clientUpdatedAt: z.string().datetime().optional()
});

const DeviceSchema = z.object({
  deviceId: z.string().min(4).max(128),
  platform: z.string().max(32).optional(),
  appVersion: z.string().max(32).optional(),
  fcmToken: z.string().max(512).optional()
});

export function createUserRouter(env, store) {
  const router = Router();
  const requireUser = requireUserAuth(env, store);

  router.get('/favorites', requireUser, async (req, res, next) => {
    try {
      const favorites = await store.listFavorites(req.user.publicId);
      return res.status(200).json({ favorites });
    } catch (err) {
      return next(err);
    }
  });

  router.put('/favorites/:movieId', requireUser, async (req, res, next) => {
    try {
      const fav = await store.addFavorite(req.user.publicId, req.params.movieId);
      return res.status(200).json({ favorite: fav });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/favorites/:movieId', requireUser, async (req, res, next) => {
    try {
      await store.removeFavorite(req.user.publicId, req.params.movieId);
      return res.status(200).json({ removed: true });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/history', requireUser, async (req, res, next) => {
    try {
      const entries = await store.listWatchProgress(req.user.publicId);
      return res.status(200).json({ history: entries });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/history', requireUser, async (req, res, next) => {
    try {
      await store.clearWatchProgress(req.user.publicId);
      return res.status(200).json({ cleared: true });
    } catch (err) {
      return next(err);
    }
  });

  router.put('/progress/:movieId', requireUser, validateBody(ProgressSchema), async (req, res, next) => {
    try {
      const result = await store.upsertWatchProgressLww(
        req.user.publicId,
        req.params.movieId,
        req.validatedBody
      );
      return res.status(200).json(result);
    } catch (err) {
      return next(err);
    }
  });

  router.get('/users/me/preferences', requireUser, async (req, res, next) => {
    try {
      const preferences = await store.getPreferences(req.user.publicId);
      return res.status(200).json({ preferences });
    } catch (err) {
      return next(err);
    }
  });

  router.put('/users/me/preferences', requireUser, validateBody(PreferencesSchema), async (req, res, next) => {
    try {
      const preferences = await store.upsertPreferencesLww(req.user.publicId, req.validatedBody);
      return res.status(200).json({ preferences });
    } catch (err) {
      return next(err);
    }
  });

  router.put('/users/me/devices', requireUser, validateBody(DeviceSchema), async (req, res, next) => {
    try {
      const device = await store.upsertDevice({
        userId: req.user.publicId,
        ...req.validatedBody
      });
      return res.status(200).json({ device: { deviceId: device.deviceId, platform: device.platform } });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/notifications', requireUser, async (req, res, next) => {
    try {
      const notifications = await store.listNotifications(req.user.publicId);
      return res.status(200).json({ notifications });
    } catch (err) {
      return next(err);
    }
  });

  router.patch('/notifications/read-all', requireUser, async (req, res, next) => {
    try {
      await store.markAllNotificationsRead(req.user.publicId);
      return res.status(200).json({ ok: true });
    } catch (err) {
      return next(err);
    }
  });

  router.patch('/notifications/:id/read', requireUser, async (req, res, next) => {
    try {
      await store.markNotificationRead(req.user.publicId, req.params.id);
      return res.status(200).json({ ok: true });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
