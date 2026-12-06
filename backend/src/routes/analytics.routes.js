import { Router } from 'express';
import { z } from 'zod';
import { requireUserAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/errorHandler.js';

const AnalyticsEventSchema = z.object({
  eventId: z.string().min(8).max(128),
  movieId: z.string().max(64).optional(),
  sessionId: z.string().max(64).optional(),
  eventType: z.enum([
    'MOVIE_VIEW',
    'WATCH_HEARTBEAT',
    'WATCH_COMPLETE',
    'DOWNLOAD_START',
    'DOWNLOAD_COMPLETE',
    'SEARCH_QUERY',
    'MOVIE_DISMISS'
  ]),
  watchedMs: z.number().min(0).optional(),
  completionPercent: z.number().min(0).max(100).optional(),
  metadata: z.record(z.string(), z.unknown()).optional()
});

export function createAnalyticsRouter(env, store) {
  const router = Router();
  const requireUser = requireUserAuth(env, store);

  router.post('/events', requireUser, validateBody(AnalyticsEventSchema), async (req, res, next) => {
    try {
      const prefs = await store.getPreferences(req.user.publicId);
      if (prefs.analyticsConsent === false && req.validatedBody.eventType === 'SEARCH_QUERY') {
        return res.status(200).json({ recorded: false, reason: 'ANALYTICS_CONSENT_OFF' });
      }

      if (req.validatedBody.eventType === 'MOVIE_DISMISS' && req.validatedBody.movieId) {
        const dismissed = new Set(prefs.dismissedMovieIds || []);
        dismissed.add(req.validatedBody.movieId);
        await store.upsertPreferencesLww(req.user.publicId, {
          dismissedMovieIds: Array.from(dismissed)
        });
      }

      const result = await store.recordAnalyticsEventIdempotent({
        ...req.validatedBody,
        userId: req.user.publicId,
        occurredAt: new Date()
      });
      return res.status(200).json({ recorded: result.inserted });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
