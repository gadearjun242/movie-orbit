import { Router } from 'express';
import { z } from 'zod';
import { optionalUserAuth, requireUserAuth } from '../middleware/auth.js';
import { validateBody } from '../middleware/errorHandler.js';

const AdEventSchema = z.object({
  idempotencyKey: z.string().min(8).max(128),
  campaignId: z.string().min(2).max(64),
  movieId: z.string().max(64).optional(),
  sessionId: z.string().max(64).optional(),
  slotIndex: z.number().int().min(0).max(10).optional(),
  eventType: z.enum(['IMPRESSION', 'CLICK', 'SKIP', 'COMPLETE'])
});

export function createAdsRouter(env, store) {
  const router = Router();
  const optionalUser = optionalUserAuth(env, store);
  const requireUser = requireUserAuth(env, store);

  router.get('/eligible', optionalUser, async (req, res, next) => {
    try {
      const placement = typeof req.query.placement === 'string' ? req.query.placement : null;
      const now = Date.now();
      const campaigns = await store.listAdCampaigns({ status: 'ACTIVE' });
      const active = campaigns
        .filter((c) => {
          const startOk = new Date(c.startAt).getTime() <= now;
          const endOk = new Date(c.endAt).getTime() >= now;
          const placementOk = !placement || c.placement === placement;
          return startOk && endOk && placementOk;
        })
        .sort((a, b) => (b.priority || 0) - (a.priority || 0))
        .map((c) => ({
          id: c.publicId,
          title: c.title,
          advertiserName: c.advertiserName,
          placement: c.placement,
          mediaType: c.mediaType,
          mediaUrl: c.mediaUrl,
          clickThroughUrl: c.clickThroughUrl || '',
          durationSeconds: c.durationSeconds || 15,
          skipAfterSeconds: c.skipAfterSeconds || 5
        }));

      return res.status(200).json({ ads: active });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/events', requireUser, validateBody(AdEventSchema), async (req, res, next) => {
    try {
      const result = await store.recordAdEventIdempotent({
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
