import { Router } from 'express';
import { z } from 'zod';
import { getConfigDiagnostics } from '../config/env.js';
import { requireAdminAuth } from '../middleware/auth.js';
import { ApiError, validateBody } from '../middleware/errorHandler.js';
import { hashPassword, isSafeHttpUrl, signAdminToken, verifyPassword } from '../security/tokens.js';
import { buildDashboardAnalytics } from '../services/analyticsService.js';
import {
  dispatchPersonalizedRecommendationNotifications,
  dispatchPushNotification,
  dispatchTopicPushNotification,
  notifyAllUsersOfNewMovie,
  renderDynamicNotificationText
} from '../services/fcmService.js';
import { callTelegramBotApi, extractSourcePostMedia } from '../services/telegramBotService.js';
import { fetchTmdbMovieById, searchTmdbMovies } from '../services/tmdbService.js';
import {
  inferQualityFromFileName,
  normalizeQualityLabel,
  sortAssetsByQuality
} from '../utils/videoQuality.js';

const AdminAuthSchema = z.object({
  email: z.string().email().max(120),
  password: z.string().min(8).max(128),
  displayName: z.string().min(2).max(80).optional()
});

const CastMemberSchema = z.object({
  id: z.string().max(64).optional(),
  name: z.string().min(1).max(120),
  characterName: z.string().max(120).optional(),
  role: z.string().max(60).optional(),
  profileUrl: z.string().max(512).optional()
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
  popularity: z.number().min(0).max(100000).optional(),
  posterUrl: z.string().max(512).optional(),
  backdropUrl: z.string().max(512).optional(),
  trailerUrl: z.string().max(512).optional(),
  director: z.string().max(120).optional(),
  cast: z.array(CastMemberSchema).max(40).optional(),
  status: z.enum(['DRAFT', 'PUBLISHED', 'UNAVAILABLE', 'ARCHIVED']).optional(),
  isFeatured: z.boolean().optional(),
  adminApproved: z.boolean().optional(),
  assetId: z.string().max(64).optional(),
  assetIds: z.array(z.string().max(64)).max(20).optional()
});

const ManualAssetSchema = z.object({
  sourceChatId: z.string().min(1).max(64).optional(),
  sourceMessageId: z.number().int().min(1),
  fileId: z.string().max(256).optional(),
  fileUniqueId: z.string().max(256).optional(),
  fileName: z.string().min(1).max(260),
  mimeType: z.string().max(80).optional(),
  fileSizeBytes: z.number().min(0).optional(),
  durationSeconds: z.number().int().min(0).optional(),
  qualityLabel: z.string().max(32).optional(),
  codec: z.string().max(40).optional(),
  resolution: z.string().max(32).optional(),
  isDefault: z.boolean().optional(),
  movieId: z.string().max(64).optional()
});

const AssetUpdateSchema = z.object({
  qualityLabel: z.string().min(1).max(32).optional(),
  fileName: z.string().min(1).max(260).optional(),
  mimeType: z.string().max(80).optional(),
  fileSizeBytes: z.number().min(0).optional(),
  durationSeconds: z.number().int().min(0).optional(),
  codec: z.string().max(40).optional(),
  resolution: z.string().max(32).optional(),
  isDefault: z.boolean().optional(),
  movieId: z.string().max(64).optional()
});

const LinkMovieAssetSchema = z.object({
  assetId: z.string().max(64).optional(),
  qualityLabel: z.string().max(32).optional(),
  isDefault: z.boolean().optional(),
  sourceChatId: z.string().max(64).optional(),
  sourceMessageId: z.number().int().min(1).optional(),
  fileId: z.string().max(256).optional(),
  fileUniqueId: z.string().max(256).optional(),
  fileName: z.string().max(260).optional(),
  mimeType: z.string().max(80).optional(),
  fileSizeBytes: z.number().min(0).optional(),
  durationSeconds: z.number().int().min(0).optional(),
  codec: z.string().max(40).optional()
});

const UserStatusSchema = z.object({
  accountStatus: z.enum(['ACTIVE', 'SUSPENDED'])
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
  kind: z.enum(['NEW_MOVIE', 'FAVORITE_UPDATE', 'TELEGRAM_ACCOUNT', 'DOWNLOAD_COMPLETE', 'RECOMMENDATION', 'ANNOUNCEMENT']),
  targetMovieId: z.string().max(64).optional(),
  targetRoute: z.string().max(200).optional(),
  imageUrl: z.string().max(512).optional(),
  userId: z.string().max(64).optional(),
  segment: z.enum(['ALL', 'SINGLE_USER', 'GENRE', 'LANGUAGE', 'CONNECTED_CHANNEL', 'UNFINISHED_WATCH', 'RECOMMENDATIONS_OPTED_IN']).optional(),
  segmentValue: z.string().max(80).optional()
});

const RecommendationRunSchema = z.object({
  dryRun: z.boolean().optional(),
  cooldownDays: z.number().int().min(0).max(90).optional(),
  includeContinueWatching: z.boolean().optional(),
  maxUsers: z.number().int().min(1).max(1000).optional()
});

const MovieFeaturedSchema = z.object({
  isFeatured: z.boolean()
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

  router.get('/auth/me', requireAnyAdmin, (req, res) => {
    return res.status(200).json({
      admin: {
        id: req.admin.publicId,
        email: req.admin.email,
        displayName: req.admin.displayName,
        role: req.admin.role
      }
    });
  });

  router.get('/overview', requireAnyAdmin, async (req, res, next) => {
    try {
      const [
        movies,
        assets,
        channels,
        campaigns,
        users,
        analyticsEvents,
        adEvents,
        deliveries,
        userPreferences,
        userDevices
      ] = await Promise.all([
        store.listMovies(),
        store.listMovieAssets(),
        store.listConnectedChannelUsers(),
        store.listAdCampaigns(),
        store.listUsers(),
        store.listAnalyticsEvents(),
        store.listAdEvents(),
        store.listAllDeliveries(),
        store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([]),
        store.listAllUserDevices ? store.listAllUserDevices() : Promise.resolve([])
      ]);

      const analytics = buildDashboardAnalytics({
        users,
        movies,
        analyticsEvents,
        adEvents,
        userPreferences,
        fromDate: req.query.from,
        toDate: req.query.to
      });

      const deliveriesSummary = {
        total: deliveries.length,
        queued: deliveries.filter((d) => d.state === 'QUEUED').length,
        delivering: deliveries.filter((d) => d.state === 'DELIVERING').length,
        delivered: deliveries.filter((d) => d.state === 'DELIVERED').length,
        failed: deliveries.filter((d) => d.state === 'FAILED').length
      };

      const diagnostics = getConfigDiagnostics(env);
      const uniqueFcmTokens = new Set(userDevices.map((d) => d.fcmToken).filter(Boolean)).size;

      return res.status(200).json({
        kpis: {
          publishedMovies: movies.filter((m) => m.status === 'PUBLISHED').length,
          draftMovies: movies.filter((m) => m.status === 'DRAFT').length,
          unmatchedAssets: assets.filter((a) => a.matchStatus !== 'LINKED').length,
          linkedChannels: channels.length,
          activeAds: campaigns.filter((c) => c.status === 'ACTIVE').length,
          failedDeliveries: deliveriesSummary.failed,
          queuedDeliveries: deliveriesSummary.queued,
          pushReadyDevices: uniqueFcmTokens
        },
        deliveriesSummary,
        notificationsSummary: {
          fcmConfigured: diagnostics.fcmConfigured,
          registeredTokens: uniqueFcmTokens,
          optedInUsers: users.length - userPreferences.filter((p) => p.notificationsEnabled === false).length
        },
        analytics,
        diagnostics
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/movies', requireAnyAdmin, async (_req, res, next) => {
    try {
      const [movies, assets] = await Promise.all([store.listMovies(), store.listMovieAssets()]);
      const assetsByMovie = new Map();
      for (const a of assets) {
        if (!a.movieId) continue;
        const arr = assetsByMovie.get(a.movieId) || [];
        arr.push(a);
        assetsByMovie.set(a.movieId, arr);
      }
      const enriched = movies.map((m) => {
        const linked = sortAssetsByQuality(assetsByMovie.get(m.publicId) || []);
        return {
          ...m,
          qualityCount: linked.length,
          qualities: linked.map((a) => ({
            publicId: a.publicId,
            assetId: a.publicId,
            qualityLabel: normalizeQualityLabel(a.qualityLabel || inferQualityFromFileName(a.fileName)),
            fileName: a.fileName,
            fileSizeBytes: Number(a.fileSizeBytes || 0),
            durationSeconds: Number(a.durationSeconds || 0),
            sourceMessageId: Number(a.sourceMessageId || 0),
            codec: a.codec || '',
            isDefault: Boolean(a.isDefault)
          }))
        };
      });
      return res.status(200).json({ movies: enriched });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/movies', requireEditor, validateBody(MovieUpsertSchema), async (req, res, next) => {
    try {
      const { assetId, assetIds, ...moviePayload } = req.validatedBody;
      for (const urlField of [moviePayload.posterUrl, moviePayload.backdropUrl, moviePayload.trailerUrl]) {
        if (urlField && !isSafeHttpUrl(urlField)) {
          return next(new ApiError(400, 'UNSAFE_URL', 'Media URLs must use public http or https hosts.'));
        }
      }
      if (Array.isArray(moviePayload.cast)) {
        for (const member of moviePayload.cast) {
          if (member.profileUrl && !isSafeHttpUrl(member.profileUrl)) {
            return next(new ApiError(400, 'UNSAFE_URL', 'Cast profile URLs must use public http or https hosts.'));
          }
        }
      }
      const existingMovie = moviePayload.publicId
        ? await store.findMovieById(moviePayload.publicId)
        : null;
      const saved = await store.upsertMovie({
        ...moviePayload,
        ratingSource: moviePayload.tmdbId ? 'TMDB' : 'ADMIN',
        adminApproved: moviePayload.adminApproved ?? true
      });
      const toLink = new Set([
        ...(assetId ? [assetId] : []),
        ...(Array.isArray(assetIds) ? assetIds.filter(Boolean) : [])
      ]);
      for (const id of toLink) {
        await store.updateMovieAsset(id, { movieId: saved.publicId, matchStatus: 'LINKED' });
      }
      const becamePublished =
        saved.status === 'PUBLISHED' && (!existingMovie || existingMovie.status !== 'PUBLISHED');
      if (becamePublished && req.body?.notifyUsers !== false) {
        await notifyAllUsersOfNewMovie({ env, store, movie: saved }).catch(() => {});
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

  router.post('/movies/:movieId/assets', requireEditor, validateBody(LinkMovieAssetSchema), async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.movieId);
      if (!movie) {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not found.'));
      }
      const body = req.validatedBody;
      let asset;
      if (body.assetId) {
        const existing = store.findAssetById
          ? await store.findAssetById(body.assetId)
          : (await store.listMovieAssets()).find((a) => a.publicId === body.assetId);
        if (!existing) {
          return next(new ApiError(404, 'ASSET_NOT_FOUND', 'Channel asset not found.'));
        }
        const qualityLabel = normalizeQualityLabel(
          body.qualityLabel || existing.qualityLabel || inferQualityFromFileName(existing.fileName)
        );
        asset = await store.updateMovieAsset(existing.publicId, {
          movieId: movie.publicId,
          matchStatus: 'LINKED',
          qualityLabel,
          ...(body.codec !== undefined ? { codec: body.codec.trim() } : {})
        });
      } else {
        if (!body.sourceMessageId || !body.fileName?.trim()) {
          return next(
            new ApiError(400, 'ASSET_FIELDS_REQUIRED', 'Provide either an existing assetId or sourceMessageId + fileName.')
          );
        }
        const sourceChatId = (body.sourceChatId || env.telegramSourceChannelId || '-100source').trim();
        const qualityLabel = normalizeQualityLabel(
          body.qualityLabel || inferQualityFromFileName(body.fileName)
        );
        asset = await store.createOrFindMovieAsset({
          sourceChatId,
          sourceMessageId: body.sourceMessageId,
          fileId: body.fileId?.trim() || `tg_msg_${body.sourceMessageId}`,
          fileUniqueId: body.fileUniqueId?.trim() || `uniq_${sourceChatId}_${body.sourceMessageId}`,
          fileName: body.fileName.trim(),
          mimeType: body.mimeType?.trim() || 'video/mp4',
          fileSizeBytes: Number(body.fileSizeBytes || 0),
          durationSeconds: Number(body.durationSeconds || 0),
          qualityLabel,
          codec: body.codec?.trim() || '',
          movieId: movie.publicId,
          matchStatus: 'LINKED'
        });
        if (asset.movieId !== movie.publicId || asset.qualityLabel !== qualityLabel) {
          asset = await store.updateMovieAsset(asset.publicId, {
            movieId: movie.publicId,
            matchStatus: 'LINKED',
            qualityLabel,
            ...(body.fileSizeBytes ? { fileSizeBytes: Number(body.fileSizeBytes) } : {}),
            ...(body.durationSeconds ? { durationSeconds: Number(body.durationSeconds) } : {}),
            ...(body.codec !== undefined ? { codec: body.codec.trim() } : {})
          });
        }
      }

      if (body.isDefault && store.setDefaultMovieAsset && asset) {
        asset = await store.setDefaultMovieAsset(movie.publicId, asset.publicId);
      }

      const linkedAssets = store.findAssetsForMovie
        ? await store.findAssetsForMovie(movie.publicId)
        : [asset].filter(Boolean);

      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'MOVIE_ASSET_LINKED',
        targetType: 'MOVIE',
        targetId: movie.publicId,
        summary: `Linked ${asset?.qualityLabel || 'HD'} (${asset?.fileName || asset?.publicId}) to ${movie.title}`
      });

      return res.status(200).json({ asset, assets: linkedAssets });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/movies/:movieId/assets/:assetId', requireEditor, async (req, res, next) => {
    try {
      const { movieId, assetId } = req.params;
      const updated = store.unlinkMovieAsset
        ? await store.unlinkMovieAsset(assetId)
        : await store.updateMovieAsset(assetId, { movieId: '', matchStatus: 'UNMATCHED', isDefault: false });
      if (!updated) {
        return next(new ApiError(404, 'ASSET_NOT_FOUND', 'Channel asset not found.'));
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'MOVIE_ASSET_UNLINKED',
        targetType: 'MOVIE',
        targetId: movieId,
        summary: `Unlinked asset ${assetId} from movie ${movieId}`
      });
      return res.status(200).json({ unlinked: true, asset: updated });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/movies/:movieId', requireEditor, async (req, res, next) => {
    try {
      const existing = await store.findMovieById(req.params.movieId);
      if (!existing) {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not found.'));
      }
      await store.deleteMovie(req.params.movieId);
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'MOVIE_DELETED',
        targetType: 'MOVIE',
        targetId: req.params.movieId,
        summary: `Deleted movie ${existing.title}`
      });
      return res.status(200).json({ deleted: true });
    } catch (err) {
      return next(err);
    }
  });

  router.patch('/movies/:movieId/featured', requireEditor, validateBody(MovieFeaturedSchema), async (req, res, next) => {
    try {
      const existing = await store.findMovieById(req.params.movieId);
      if (!existing) {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not found.'));
      }
      const saved = await store.upsertMovie({
        publicId: existing.publicId,
        isFeatured: req.validatedBody.isFeatured
      });
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'MOVIE_FEATURED_TOGGLED',
        targetType: 'MOVIE',
        targetId: saved.publicId,
        summary: `${saved.title} featured=${saved.isFeatured}`
      });
      return res.status(200).json({ movie: saved });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/movies/:movieId/notify', requireEditor, async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.movieId);
      if (!movie) {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not found.'));
      }
      const result = await notifyAllUsersOfNewMovie({ env, store, movie });
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'MOVIE_ALERT_SENT',
        targetType: 'MOVIE',
        targetId: movie.publicId,
        summary: `Alerted ${result.notifiedUsers} users (${result.personalizedMatches} interest matches) for ${movie.title}`
      });
      return res.status(200).json(result);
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
      if (saved.status === 'PUBLISHED' && req.body?.notifyUsers !== false) {
        await notifyAllUsersOfNewMovie({ env, store, movie: saved }).catch(() => {});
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

  router.post('/assets', requireEditor, validateBody(ManualAssetSchema), async (req, res, next) => {
    try {
      const body = req.validatedBody;
      const sourceChatId = (body.sourceChatId || env.telegramSourceChannelId || '-100source').trim();
      const qualityLabel = normalizeQualityLabel(
        body.qualityLabel || inferQualityFromFileName(body.fileName)
      );
      const asset = await store.createOrFindMovieAsset({
        sourceChatId,
        sourceMessageId: body.sourceMessageId,
        fileId: body.fileId?.trim() || `tg_msg_${body.sourceMessageId}`,
        fileUniqueId: body.fileUniqueId?.trim() || `uniq_${sourceChatId}_${body.sourceMessageId}`,
        fileName: body.fileName.trim(),
        mimeType: body.mimeType?.trim() || 'video/mp4',
        fileSizeBytes: Number(body.fileSizeBytes || 0),
        durationSeconds: Number(body.durationSeconds || 0),
        qualityLabel,
        codec: body.codec?.trim() || '',
        resolution: body.resolution?.trim() || '',
        movieId: body.movieId?.trim() || '',
        matchStatus: body.movieId?.trim() ? 'LINKED' : 'UNMATCHED'
      });
      if (body.isDefault && body.movieId?.trim() && store.setDefaultMovieAsset) {
        await store.setDefaultMovieAsset(body.movieId.trim(), asset.publicId);
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'ASSET_REGISTERED',
        targetType: 'MOVIE_ASSET',
        targetId: asset.publicId,
        summary: `Registered ${asset.fileName} (${qualityLabel} · Msg #${asset.sourceMessageId})`
      });
      return res.status(201).json({ asset });
    } catch (err) {
      return next(err);
    }
  });

  router.patch('/assets/:assetId', requireEditor, validateBody(AssetUpdateSchema), async (req, res, next) => {
    try {
      const body = req.validatedBody;
      const existing = store.findAssetById
        ? await store.findAssetById(req.params.assetId)
        : (await store.listMovieAssets()).find((a) => a.publicId === req.params.assetId);
      if (!existing) {
        return next(new ApiError(404, 'ASSET_NOT_FOUND', 'Channel asset not found.'));
      }
      const patch = {};
      if (body.qualityLabel !== undefined) patch.qualityLabel = normalizeQualityLabel(body.qualityLabel);
      if (body.fileName !== undefined) patch.fileName = body.fileName.trim();
      if (body.mimeType !== undefined) patch.mimeType = body.mimeType.trim();
      if (body.fileSizeBytes !== undefined) patch.fileSizeBytes = Number(body.fileSizeBytes);
      if (body.durationSeconds !== undefined) patch.durationSeconds = Number(body.durationSeconds);
      if (body.codec !== undefined) patch.codec = body.codec.trim();
      if (body.resolution !== undefined) patch.resolution = body.resolution.trim();
      if (body.movieId !== undefined) {
        patch.movieId = body.movieId.trim();
        patch.matchStatus = patch.movieId ? 'LINKED' : 'UNMATCHED';
        if (!patch.movieId) patch.isDefault = false;
      }

      let updated = await store.updateMovieAsset(existing.publicId, patch);
      const targetMovieId = updated?.movieId || existing.movieId;
      if (body.isDefault === true && targetMovieId && store.setDefaultMovieAsset) {
        updated = await store.setDefaultMovieAsset(targetMovieId, existing.publicId);
      } else if (body.isDefault === false) {
        updated = await store.updateMovieAsset(existing.publicId, { isDefault: false });
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'ASSET_UPDATED',
        targetType: 'MOVIE_ASSET',
        targetId: existing.publicId,
        summary: `Updated ${updated?.fileName || existing.publicId} (${updated?.qualityLabel || 'HD'})`
      });
      return res.status(200).json({ asset: updated });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/assets/sync', requireEditor, async (req, res, next) => {
    try {
      if (!env.telegramBotToken) {
        return next(new ApiError(503, 'TELEGRAM_BOT_NOT_CONFIGURED', 'TELEGRAM_BOT_TOKEN is not configured on the backend.'));
      }
      let updates = [];
      try {
        updates = await callTelegramBotApi(
          'getUpdates',
          { limit: 100, timeout: 0, allowed_updates: ['channel_post', 'edited_channel_post'] },
          env
        );
      } catch (err) {
        if (String(err.message || '').toLowerCase().includes('webhook')) {
          return res.status(200).json({
            synced: 0,
            webhookActive: true,
            message: 'Telegram Bot webhook is active; new posts arrive automatically. Use Register Channel Video for earlier posts.'
          });
        }
        throw err;
      }

      const imported = [];
      for (const update of Array.isArray(updates) ? updates : []) {
        const media = extractSourcePostMedia(update);
        if (!media) continue;
        if (env.telegramSourceChannelId && media.sourceChatId !== String(env.telegramSourceChannelId)) {
          continue;
        }
        let suggestedTmdbId = null;
        if (env.tmdbApiKey) {
          try {
            const cleanQuery = media.fileName.replace(/\.[^.]+$/, '').replace(/[._-]+/g, ' ').trim();
            if (cleanQuery) {
              const matches = await searchTmdbMovies(cleanQuery, env);
              suggestedTmdbId = matches[0]?.tmdbId || null;
            }
          } catch {
            // Optional suggestion only
          }
        }
        const asset = await store.createOrFindMovieAsset({
          ...media,
          matchStatus: suggestedTmdbId ? 'SUGGESTED' : 'UNMATCHED',
          suggestedTmdbId
        });
        imported.push(asset);
      }

      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'ASSETS_SYNCED',
        targetType: 'MOVIE_ASSET',
        summary: `Synced ${imported.length} video asset(s) from Telegram channel updates`
      });

      return res.status(200).json({
        synced: imported.length,
        webhookActive: false,
        assets: imported
      });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/assets/:assetId', requireEditor, async (req, res, next) => {
    try {
      const deleted = await store.deleteMovieAsset(req.params.assetId);
      if (!deleted) {
        return next(new ApiError(404, 'ASSET_NOT_FOUND', 'Channel asset not found.'));
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'ASSET_DELETED',
        targetType: 'MOVIE_ASSET',
        targetId: req.params.assetId,
        summary: `Deleted channel asset ${req.params.assetId}`
      });
      return res.status(200).json({ deleted: true });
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

  router.post('/deliveries/retry-failed', requireEditor, async (req, res, next) => {
    try {
      const retried = await store.retryFailedDeliveries();
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'DELIVERIES_RETRY_FAILED',
        targetType: 'DELIVERY',
        summary: `Re-queued ${retried} failed delivery job(s)`
      });
      return res.status(200).json({ retried });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/deliveries/:userId/:movieId/retry', requireEditor, async (req, res, next) => {
    try {
      const { userId, movieId } = req.params;
      const existing = await store.findDelivery(userId, movieId);
      if (!existing) {
        return next(new ApiError(404, 'DELIVERY_NOT_FOUND', 'Delivery record not found.'));
      }
      const delivery = await store.upsertDelivery({
        userId,
        movieId,
        state: 'QUEUED',
        lastError: '',
        nextAttemptAt: new Date()
      });
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'DELIVERY_RETRIED',
        targetType: 'DELIVERY',
        targetId: `${userId}:${movieId}`,
        summary: `Re-queued delivery for ${movieId} -> ${userId}`
      });
      return res.status(200).json({ delivery });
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
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'DELIVERY_QUEUED',
        targetType: 'MOVIE',
        targetId: movie.publicId,
        summary: `Queued ${movie.title} for ${queued} connected channel(s)`
      });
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

  router.delete('/ads/:campaignId', requireEditor, async (req, res, next) => {
    try {
      const deleted = await store.deleteAdCampaign(req.params.campaignId);
      if (!deleted) {
        return next(new ApiError(404, 'AD_NOT_FOUND', 'Ad campaign not found.'));
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'AD_CAMPAIGN_DELETED',
        targetType: 'AD_CAMPAIGN',
        targetId: req.params.campaignId,
        summary: `Deleted ad campaign ${req.params.campaignId}`
      });
      return res.status(200).json({ deleted: true });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/notifications/templates', requireAnyAdmin, (_req, res) => {
    return res.status(200).json({
      tokens: ['{{firstName}}', '{{displayName}}', '{{movieTitle}}', '{{movieYear}}', '{{genre}}'],
      templates: [
        {
          id: 'new_release_spotlight',
          label: 'New Release Spotlight',
          kind: 'NEW_MOVIE',
          segment: 'ALL',
          title: 'Now Streaming: {{movieTitle}} ({{movieYear}})',
          body: 'Hey {{firstName}}, {{movieTitle}} just landed in MovieOrbit! Stream or download it offline now.',
          targetRoute: ''
        },
        {
          id: 'genre_interest_pick',
          label: 'Genre Interest Match',
          kind: 'RECOMMENDATION',
          segment: 'GENRE',
          title: '{{firstName}}, a fresh {{genre}} pick awaits',
          body: 'Because you enjoy {{genre}}, check out {{movieTitle}} tonight on MovieOrbit.',
          targetRoute: ''
        },
        {
          id: 'continue_watching_nudge',
          label: 'Continue Watching Nudge',
          kind: 'RECOMMENDATION',
          segment: 'UNFINISHED_WATCH',
          title: 'Pick up where you left off, {{firstName}}',
          body: 'Your watchlist is waiting — jump back into your unfinished movie in 1 tap.',
          targetRoute: 'movieorbit://history'
        },
        {
          id: 'channel_ready_reminder',
          label: 'Personal Channel Reminder',
          kind: 'TELEGRAM_ACCOUNT',
          segment: 'CONNECTED_CHANNEL',
          title: 'Your Personal Channel Is Ready',
          body: 'Hi {{firstName}}, browse our latest full-HD releases ready for instant streaming or offline download.',
          targetRoute: 'movieorbit://movies'
        },
        {
          id: 'weekend_announcement',
          label: 'Platform Announcement',
          kind: 'ANNOUNCEMENT',
          segment: 'ALL',
          title: 'Weekend Cinema Drop on MovieOrbit',
          body: 'Hey {{firstName}}, fresh titles and faster offline downloads are live. Explore what is trending now!',
          targetRoute: 'movieorbit://home'
        }
      ]
    });
  });

  router.get('/notifications/history', requireAnyAdmin, async (req, res, next) => {
    try {
      const kind = typeof req.query.kind === 'string' ? req.query.kind : 'ALL';
      const [history, users, devices, prefs] = await Promise.all([
        store.listNotificationHistory ? store.listNotificationHistory({ limit: 150, kind }) : Promise.resolve([]),
        store.listUsers(),
        store.listAllUserDevices ? store.listAllUserDevices() : Promise.resolve([]),
        store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([])
      ]);
      const userMap = new Map(users.map((u) => [u.publicId, u]));
      const diagnostics = getConfigDiagnostics(env);
      const uniqueTokens = new Set(devices.map((d) => d.fcmToken).filter(Boolean)).size;
      const optedOutCount = prefs.filter((p) => p.notificationsEnabled === false).length;

      return res.status(200).json({
        diagnostics: {
          fcmConfigured: diagnostics.fcmConfigured,
          registeredTokens: uniqueTokens,
          totalUsers: users.length,
          optedInUsers: Math.max(0, users.length - optedOutCount)
        },
        notifications: history.map((item) => ({
          ...item,
          userDisplayName: userMap.get(item.userId)?.displayName || item.userId
        }))
      });
    } catch (err) {
      return next(err);
    }
  });

  router.post('/notifications/recommendations/run', requireEditor, validateBody(RecommendationRunSchema), async (req, res, next) => {
    try {
      const opts = req.validatedBody || {};
      const result = await dispatchPersonalizedRecommendationNotifications({
        env,
        store,
        dryRun: Boolean(opts.dryRun),
        cooldownDays: opts.cooldownDays ?? 7,
        includeContinueWatching: opts.includeContinueWatching !== false,
        maxUsers: opts.maxUsers ?? 200
      });

      if (!opts.dryRun) {
        await store.createAuditLog({
          adminId: req.admin.publicId,
          adminEmail: req.admin.email,
          action: 'RECOMMENDATION_NOTIFICATIONS_SENT',
          targetType: 'NOTIFICATION',
          summary: `Sent ${result.sent} personalized recommendation alert(s) to ${result.eligibleUsers} eligible user(s)`
        });
      }

      return res.status(200).json(result);
    } catch (err) {
      return next(err);
    }
  });

  router.post('/notifications', requireEditor, validateBody(AdminNotificationSchema), async (req, res, next) => {
    try {
      const payload = req.validatedBody;
      if (payload.imageUrl && !isSafeHttpUrl(payload.imageUrl)) {
        return next(new ApiError(400, 'UNSAFE_IMAGE_URL', 'imageUrl must use public http or https URLs.'));
      }
      if (payload.targetRoute && !payload.targetRoute.startsWith('movieorbit://')) {
        return next(new ApiError(400, 'INVALID_TARGET_ROUTE', 'targetRoute must use the movieorbit:// scheme.'));
      }

      const [allUsers, allPrefs, connectedChannels, allProgress, linkedMovie] = await Promise.all([
        store.listUsers(),
        store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([]),
        store.listConnectedChannelUsers(),
        store.listAllWatchProgress ? store.listAllWatchProgress() : Promise.resolve([]),
        payload.targetMovieId ? store.findMovieById(payload.targetMovieId) : Promise.resolve(null)
      ]);

      const prefByUser = new Map(allPrefs.map((p) => [p.userId, p]));
      const connectedIds = new Set(connectedChannels.map((c) => c.userId));
      const unfinishedUserIds = new Set(
        allProgress.filter((w) => !w.completed && (Number(w.positionMs) || 0) > 60_000).map((w) => w.userId)
      );

      const segment = payload.userId ? 'SINGLE_USER' : (payload.segment || 'ALL');
      const segmentValue = (payload.segmentValue || '').trim().toLowerCase();

      let targetUsers = allUsers.filter((u) => u.accountStatus !== 'SUSPENDED' && u.accountStatus !== 'DELETED');
      if (segment === 'SINGLE_USER' && payload.userId) {
        targetUsers = allUsers.filter((u) => u.publicId === payload.userId);
      } else if (segment === 'GENRE' && segmentValue) {
        targetUsers = targetUsers.filter((u) => {
          const prefs = prefByUser.get(u.publicId);
          return (prefs?.favoriteGenres || []).some((g) => g.toLowerCase() === segmentValue);
        });
      } else if (segment === 'LANGUAGE' && segmentValue) {
        targetUsers = targetUsers.filter((u) => {
          const prefs = prefByUser.get(u.publicId);
          return (
            (prefs?.preferredLanguages || []).some((l) => l.toLowerCase() === segmentValue) ||
            (prefs?.appLanguage || '').toLowerCase() === segmentValue
          );
        });
      } else if (segment === 'CONNECTED_CHANNEL') {
        targetUsers = targetUsers.filter((u) => connectedIds.has(u.publicId));
      } else if (segment === 'UNFINISHED_WATCH') {
        targetUsers = targetUsers.filter((u) => unfinishedUserIds.has(u.publicId));
      } else if (segment === 'RECOMMENDATIONS_OPTED_IN') {
        targetUsers = targetUsers.filter((u) => {
          const prefs = prefByUser.get(u.publicId);
          return !prefs || prefs.recommendationsConsent !== false;
        });
      }

      const resolvedImageUrl = payload.imageUrl || linkedMovie?.posterUrl || linkedMovie?.backdropUrl || '';
      const hasDynamicTokens = /\{\{\s*(displayName|firstName)\s*\}\}/i.test(`${payload.title} ${payload.body}`);

      let sent = 0;
      let fcmDispatchedCount = 0;
      for (const u of targetUsers) {
        const prefs = prefByUser.get(u.publicId);
        const userGenre = (prefs?.favoriteGenres || [])[0] || (linkedMovie?.genres || [])[0] || '';
        const renderedTitle = renderDynamicNotificationText(payload.title, {
          user: u,
          movie: linkedMovie,
          genre: payload.segment === 'GENRE' && payload.segmentValue ? payload.segmentValue : userGenre
        });
        const renderedBody = renderDynamicNotificationText(payload.body, {
          user: u,
          movie: linkedMovie,
          genre: payload.segment === 'GENRE' && payload.segmentValue ? payload.segmentValue : userGenre
        });
        const resPush = await dispatchPushNotification({
          store,
          env,
          userId: u.publicId,
          title: renderedTitle,
          body: renderedBody,
          kind: payload.kind,
          targetMovieId: payload.targetMovieId || '',
          targetRoute: payload.targetRoute || '',
          imageUrl: resolvedImageUrl
        });
        sent += 1;
        if (resPush.fcmDispatched) fcmDispatchedCount += 1;
      }

      if (segment === 'ALL' && !hasDynamicTokens) {
        await dispatchTopicPushNotification({
          env,
          topic: payload.kind === 'NEW_MOVIE' ? 'movieorbit_new_movies' : 'movieorbit_all',
          title: renderDynamicNotificationText(payload.title, { movie: linkedMovie }),
          body: renderDynamicNotificationText(payload.body, { movie: linkedMovie }),
          kind: payload.kind,
          targetMovieId: payload.targetMovieId || '',
          targetRoute: payload.targetRoute || '',
          imageUrl: resolvedImageUrl
        }).catch(() => {});
      }

      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'NOTIFICATION_SENT',
        targetType: 'NOTIFICATION',
        summary: `[${segment}${payload.segmentValue ? `:${payload.segmentValue}` : ''}] ${payload.title} -> ${sent} user(s)`
      });
      return res.status(200).json({ sent, fcmDispatchedCount, segment });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/users', requireAnyAdmin, async (_req, res, next) => {
    try {
      const [users, channels, allPrefs, allDevices] = await Promise.all([
        store.listUsers(),
        store.listTelegramChannels(),
        store.listAllUserPreferences ? store.listAllUserPreferences() : Promise.resolve([]),
        store.listAllUserDevices ? store.listAllUserDevices() : Promise.resolve([])
      ]);
      const channelByUser = new Map(channels.map((ch) => [ch.userId, ch]));
      const prefByUser = new Map(allPrefs.map((p) => [p.userId, p]));
      const tokensByUser = new Map();
      for (const dev of allDevices) {
        if (dev.fcmToken) {
          tokensByUser.set(dev.userId, (tokensByUser.get(dev.userId) || 0) + 1);
        }
      }
      return res.status(200).json({
        users: users.map((u) => {
          const ch = channelByUser.get(u.publicId);
          const pref = prefByUser.get(u.publicId);
          return {
            id: u.publicId,
            displayName: u.displayName,
            username: u.username,
            avatarUrl: u.avatarUrl || '',
            accountStatus: u.accountStatus,
            channelStatus: ch?.status || 'NOT_CREATED',
            channelTitle: ch?.channelTitle || '',
            favoriteGenres: pref?.favoriteGenres || [],
            preferredLanguages: pref?.preferredLanguages || [],
            notificationsEnabled: pref ? pref.notificationsEnabled !== false : true,
            fcmTokensCount: tokensByUser.get(u.publicId) || 0,
            createdAt: u.createdAt,
            lastActiveAt: u.lastActiveAt
          };
        })
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/users/:userId', requireAnyAdmin, async (req, res, next) => {
    try {
      const user = await store.findUserByPublicId(req.params.userId);
      if (!user) {
        return next(new ApiError(404, 'USER_NOT_FOUND', 'User not found.'));
      }
      const [channel, devices, favorites, progress, deliveries, preferences] = await Promise.all([
        store.getTelegramChannel(user.publicId),
        store.listUserDevices(user.publicId),
        store.listFavorites(user.publicId),
        store.listWatchProgress(user.publicId),
        store.listUserDeliveries(user.publicId),
        store.getPreferences(user.publicId)
      ]);
      return res.status(200).json({
        user: {
          id: user.publicId,
          displayName: user.displayName,
          username: user.username,
          avatarUrl: user.avatarUrl || '',
          accountStatus: user.accountStatus,
          createdAt: user.createdAt,
          lastActiveAt: user.lastActiveAt
        },
        channel: channel
          ? {
              status: channel.status,
              channelTitle: channel.channelTitle,
              botPermissionsVerified: Boolean(channel.botPermissionsVerified)
            }
          : { status: 'NOT_CREATED', channelTitle: 'MovieOrbit — My Movies', botPermissionsVerified: false },
        stats: {
          devicesCount: devices.length,
          fcmTokensCount: devices.filter((d) => Boolean(d.fcmToken)).length,
          favoritesCount: favorites.length,
          watchedCount: progress.length
        },
        preferences: {
          favoriteGenres: preferences?.favoriteGenres || [],
          preferredLanguages: preferences?.preferredLanguages || [],
          notificationsEnabled: preferences?.notificationsEnabled !== false,
          recommendationsConsent: preferences?.recommendationsConsent !== false,
          appLanguage: preferences?.appLanguage || 'English'
        },
        deliveries
      });
    } catch (err) {
      return next(err);
    }
  });

  router.patch('/users/:userId/status', requireEditor, validateBody(UserStatusSchema), async (req, res, next) => {
    try {
      const updated = await store.updateUserStatus(req.params.userId, req.validatedBody.accountStatus);
      if (!updated) {
        return next(new ApiError(404, 'USER_NOT_FOUND', 'User not found.'));
      }
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'USER_STATUS_UPDATED',
        targetType: 'USER',
        targetId: updated.publicId,
        summary: `Set ${updated.displayName} status to ${updated.accountStatus}`
      });
      return res.status(200).json({
        user: {
          id: updated.publicId,
          displayName: updated.displayName,
          username: updated.username,
          accountStatus: updated.accountStatus,
          lastActiveAt: updated.lastActiveAt
        }
      });
    } catch (err) {
      return next(err);
    }
  });

  router.delete('/users/:userId', requireEditor, async (req, res, next) => {
    try {
      const existing = await store.findUserByPublicId(req.params.userId);
      if (!existing) {
        return next(new ApiError(404, 'USER_NOT_FOUND', 'User not found.'));
      }
      await store.deleteUserAccount(req.params.userId);
      await store.createAuditLog({
        adminId: req.admin.publicId,
        adminEmail: req.admin.email,
        action: 'USER_DELETED',
        targetType: 'USER',
        targetId: req.params.userId,
        summary: `Deleted user ${existing.displayName}`
      });
      return res.status(200).json({ deleted: true });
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
