import { Router } from 'express';
import { z } from 'zod';
import { getConfigDiagnostics } from '../config/env.js';
import { requireAdminAuth } from '../middleware/auth.js';
import { ApiError, validateBody } from '../middleware/errorHandler.js';
import { hashPassword, isSafeHttpUrl, signAdminToken, verifyPassword } from '../security/tokens.js';
import { buildDashboardAnalytics } from '../services/analyticsService.js';
import { dispatchPushNotification } from '../services/fcmService.js';
import { fetchTmdbMovieById, searchTmdbMovies } from '../services/tmdbService.js';

const AdminAuthSchema = z.object({
  email: z.string().email().max(120),
  password: z.string().min(8).max(128),
  displayName: z.string().min(2).max(80).optional()
});

const MovieUpsertSchema = z.object({
  publicId: z.string().max(64).optional(),
  tmdbId: z.number().int().positive().optional(),
  title: z.string().min(1).max(200),
  originalTitle: z.string().max(200).optional(),
  synopsis: z.string().max(4000).optional(),
  releaseYear: z.number().int().min(1890).max(2100).optional(),
  releaseDate: z.string().max(32).optional(),
  runtimeMinutes: z.number().int().min(0).max(1000).optional(),
  genres: z.array(z.string().max(40)).max(15).optional(),
  language: z.string().max(40).optional(),
  ageRating: z.string().max(24).optional(),
  rating: z.number().min(0).max(5).optional(),
  posterUrl: z.string().max(512).optional(),
  backdropUrl: z.string().max(512).optional(),
  trailerUrl: z.string().max(512).optional(),
  director: z.string().max(120).optional(),
  status: z.enum(['DRAFT', 'PUBLISHED', 'UNAVAILABLE', 'ARCHIVED']).optional(),
  isFeatured: z.boolean().optional(),
  adminApproved: z.boolean().optional(),
  assetId: z.string().max(64).optional()
});

const AdCampaignSchema = z.object({
  publicId: z.string().max(64).optional(),
  title: z.string().min(2).max(160),
  advertiserName: z.string().min(1).max(120),
  placement: z.enum(['BANNER_HOME', 'BANNER_DETAILS', 'VIDEO_PREROLL', 'VIDEO_MIDROLL']),
  mediaType: z.enum(['IMAGE', 'VIDEO']),
  mediaUrl: z.string().url().max(512),
  clickThroughUrl: z.string().max(512).optional(),
  durationSeconds: z.number().int().min(1).max(120).optional(),
  skipAfterSeconds: z.number().int().min(0).max(60).optional(),
  status: z.enum(['DRAFT', 'ACTIVE', 'PAUSED', 'ENDED']).optional(),
  priority: z.number().int().min(1).max(100).optional(),
  startAt: z.string().datetime(),
  endAt: z.string().datetime()
});

const AdminNotificationSchema = z.object({
  title: z.string().min(2).max(140),
  body: z.string().min(2).max(500),
  kind: z.enum(['NEW_MOVIE', 'FAVORITE_UPDATE', 'TELEGRAM_ACCOUNT', 'DOWNLOAD_COMPLETE', 'RECOMMENDATION']),
  targetMovieId: z.string().max(64).optional(),
  userId: z.string().max(64).optional()
});

export function createAdminRouter(env, store, authLimiter) {
  const router = Router();
  const requireAnyAdmin = requireAdminAuth(env, store);
  const requireEditor = requireAdminAuth(env, store, ['SUPER_ADMIN', 'CONTENT_EDITOR']);

  router.get('/auth/status', async (_req, res, next) => {
    try {
      const envConfigured = Boolean(env.adminBootstrapEmail && env.adminBootstrapPassword);
      let count = 0;
      try {
        count = await store.countAdmins();
      } catch {
        count = 0;
      }
      return res.status(200).json({
        claimRequired: !envConfigured && count === 0,
        envBootstrapConfigured: envConfigured
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/auth/claim', authLimiter, validateBody(AdminAuthSchema), async (req, res, next) => {
    try {
      if (env.adminBootstrapEmail && env.adminBootstrapPassword) {
        return next(new ApiError(409, 'ADMIN_ENV_CONFIGURED', 'Admin credentials are managed via environment variables.'));
      }
      const existingCount = await store.countAdmins();
      if (existingCount > 0) {
        return next(new ApiError(409, 'ADMIN_ALREADY_CLAIMED', 'An administrator account already exists.'));
      }
      const passwordHash = await hashPassword(req.validatedBody.password);
      const admin = await store.createAdmin({
        email: req.validatedBody.email,
        displayName: req.validatedBody.displayName || 'Principal Admin',
        passwordHash,
        role: 'SUPER_ADMIN',
        active: true
      });
      await store.createAuditLog({
        adminId: admin.publicId,
        adminEmail: admin.email,
        action: 'ADMIN_CLAIM',
        targetType: 'ADMIN_USER',
        targetId: admin.publicId,
        summary: 'First-run administrator account claimed.'
      });
      const token = signAdminToken(admin, env);
      return res.status(201).json({
        accessToken: token,
        admin: { id: admin.publicId, email: admin.email, displayName: admin.displayName, role: admin.role }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/auth/login', authLimiter, validateBody(AdminAuthSchema), async (req, res, next) => {
    try {
      const { email, password } = req.validatedBody;
      const normalizedEmail = email.toLowerCase();

      if (
        env.adminBootstrapEmail &&
        env.adminBootstrapPassword &&
        normalizedEmail === env.adminBootstrapEmail.toLowerCase() &&
        password === env.adminBootstrapPassword
      ) {
        let admin = await store.findAdminByEmail(normalizedEmail);
        if (!admin) {
          admin = await store.createAdmin({
            email: normalizedEmail,
            displayName: 'Bootstrap Super Admin',
            passwordHash: await hashPassword(password),
            role: 'SUPER_ADMIN',
            active: true
          });
        }
        const token = signAdminToken(admin, env);
        return res.status(200).json({
          accessToken: token,
          admin: { id: admin.publicId, email: admin.email, displayName: admin.displayName, role: admin.role }
        });
      }

      const admin = await store.findAdminByEmail(normalizedEmail);
      if (!admin || !admin.active) {
        return next(new ApiError(401, 'ADMIN_INVALID_CREDENTIALS', 'Invalid email or password.'));
      }
      const ok = await verifyPassword(password, admin.passwordHash);
      if (!ok) {
        return next(new ApiError(401, 'ADMIN_INVALID_CREDENTIALS', 'Invalid email or password.'));
      }
      const token = signAdminToken(admin, env);
      return res.status(200).json({
        accessToken: token,
        admin: { id: admin.publicId, email: admin.email, displayName: admin.displayName, role: admin.role }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/overview', requireAnyAdmin, async (req, res, next) => {
    try {
      const [movies, assets, channels, campaigns, users, analyticsEvents, adEvents] = await Promise.all([
        store.listMovies(),
        store.listMovieAssets(),
        store.listConnectedChannelUsers(),
        store.listAdCampaigns(),
        store.listUsers(),
        store.listAnalyticsEvents(),
        store.listAdEvents()
      ]);

      const analytics = buildDashboardAnalytics({
        users,
        movies,
        analyticsEvents,
        adEvents,
        fromDate: req.query.from,
        toDate: req.query.to
      });

      return res.status(200).json({
        kpis: {
          publishedMovies: movies.filter((m) => m.status === 'PUBLISHED').length,
          draftMovies: movies.filter((m) => m.status === 'DRAFT').length,
          unmatchedAssets: assets.filter((a) => a.matchStatus !== 'LINKED').length,
          linkedChannels: channels.length,
          activeAds: campaigns.filter((c) => c.status === 'ACTIVE').length
        },
        analytics,
        diagnostics: getConfigDiagnostics(env)
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/movies', requireAnyAdmin, async (_req, res, next) => {
    try {
      const movies = await store.listMovies();
      return res.status(200).json({ movies });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/movies', requireEditor, validateBody(MovieUpsertSchema), async (req, res, next) => {
    try {
      const { assetId, ...moviePayload } = req.validatedBody;
      for (const urlField of [moviePayload.posterUrl, moviePayload.backdropUrl, moviePayload.trailerUrl]) {
        if (urlField && !isSafeHttpUrl(urlField)) {
          return next(new ApiError(400, 'UNSAFE_URL', 'Media URLs must use public http or https hosts.'));
        }
      }
      const saved = await store.upsertMovie({
        ...moviePayload,
        adminApproved: moviePayload.adminApproved ?? true
      });
      if (assetId) {
        await store.updateMovieAsset(assetId, { movieId: saved.publicId, matchStatus: 'LINKED' });
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: moviePayload.publicId ? 'MOVIE_UPDATED' : 'MOVIE_CREATED',
        targetType: 'MOVIE',
        targetId: saved.publicId,
        summary: `${saved.title} (${saved.status})`
      });
      return res.status(200).json({ movie: saved });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/tmdb/search', requireEditor, async (req, res, next) => {
    try {
      const q = typeof req.query.q === 'string' ? req.query.q.trim() : '';
      if (!q) {
        return next(new ApiError(400, 'QUERY_REQUIRED', 'Query parameter q is required.'));
      }
      const results = await searchTmdbMovies(q, env);
      return res.status(200).json({ results });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/tmdb/import/:tmdbId', requireEditor, async (req, res, next) => {
    try {
      const metadata = await fetchTmdbMovieById(req.params.tmdbId, env);
      const assetId = typeof req.body?.assetId === 'string' ? req.body.assetId : undefined;
      const saved = await store.upsertMovie({
        ...metadata,
        status: req.body?.publish === true ? 'PUBLISHED' : 'DRAFT',
        adminApproved: false
      });
      if (assetId) {
        await store.updateMovieAsset(assetId, { movieId: saved.publicId, matchStatus: 'LINKED' });
      }
      return res.status(200).json({ movie: saved });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/assets', requireAnyAdmin, async (_req, res, next) => {
    try {
      const assets = await store.listMovieAssets();
      return res.status(200).json({ assets });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/deliveries', requireAnyAdmin, async (_req, res, next) => {
    try {
      const deliveries = await store.listAllDeliveries();
      return res.status(200).json({ deliveries });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/deliveries/:movieId/queue', requireEditor, async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.movieId);
      const asset = await store.findAssetForMovie(req.params.movieId);
      if (!movie || !asset) {
        return next(new ApiError(404, 'MOVIE_OR_ASSET_MISSING', 'Movie and linked Telegram asset are required.'));
      }
      const channels = await store.listConnectedChannelUsers();
      let queued = 0;
      for (const ch of channels) {
        if (!ch.telegramChannelId) continue;
        await store.upsertDelivery({
          userId: ch.userId,
          movieId: movie.publicId,
          assetId: asset.publicId,
          telegramChannelId: ch.telegramChannelId,
          state: 'QUEUED',
          nextAttemptAt: new Date()
        });
        queued += 1;
      }
      return res.status(200).json({ queued });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/ads', requireAnyAdmin, async (_req, res, next) => {
    try {
      const campaigns = await store.listAdCampaigns();
      return res.status(200).json({ campaigns });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/ads', requireEditor, validateBody(AdCampaignSchema), async (req, res, next) => {
    try {
      if (!isSafeHttpUrl(req.validatedBody.mediaUrl)) {
        return next(new ApiError(400, 'UNSAFE_MEDIA_URL', 'Ad mediaUrl must use public http or https URLs.'));
      }
      if (req.validatedBody.clickThroughUrl && !isSafeHttpUrl(req.validatedBody.clickThroughUrl)) {
        return next(new ApiError(400, 'UNSAFE_CLICK_URL', 'clickThroughUrl must use public http or https URLs.'));
      }
      const campaign = await store.upsertAdCampaign(req.validatedBody);
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'AD_CAMPAIGN_SAVED',
        targetType: 'AD_CAMPAIGN',
        targetId: campaign.publicId,
        summary: `${campaign.title} (${campaign.placement})`
      });
      return res.status(200).json({ campaign });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/notifications', requireEditor, validateBody(AdminNotificationSchema), async (req, res, next) => {
    try {
      const targetUsers = req.validatedBody.userId
        ? [{ publicId: req.validatedBody.userId }]
        : await store.listUsers();

      let sent = 0;
      for (const u of targetUsers) {
        await dispatchPushNotification({
          store,
          env,
          userId: u.publicId,
          title: req.validatedBody.title,
          body: req.validatedBody.body,
          kind: req.validatedBody.kind,
          targetMovieId: req.validatedBody.targetMovieId || ''
        });
        sent += 1;
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'NOTIFICATION_SENT',
        targetType: 'NOTIFICATION',
        summary: `${req.validatedBody.title} -> ${sent} users`
      });
      return res.status(200).json({ sent });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/users', requireAnyAdmin, async (_req, res, next) => {
    try {
      const users = await store.listUsers();
      return res.status(200).json({
        users: users.map((u) => ({
          id: u.publicId,
          displayName: u.displayName,
          username: u.username,
          accountStatus: u.accountStatus,
          lastActiveAt: u.lastActiveAt
        }))
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/audit-logs', requireAnyAdmin, async (_req, res, next) => {
    try {
      const logs = await store.listAuditLogs();
      return res.status(200).json({ logs });
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
