import { Router } from 'express';
import { optionalUserAuth, requireUserAuth } from '../middleware/auth.js';
import { ApiError } from '../middleware/errorHandler.js';
import { computeRecommendations } from '../services/recommendationService.js';
import { callTelegramBotApi, getTelegramBotFileUrl } from '../services/telegramBotService.js';
import {
  mapAssetQualitySummary,
  normalizeQualityLabel,
  pickPreferredAsset,
  sortAssetsByQuality
} from '../utils/videoQuality.js';

export const STREAM_MAX_CHUNK_BYTES = 2 * 1024 * 1024;
export const TELEGRAM_BOT_API_MAX_BYTES = 20 * 1024 * 1024;

export function resolveBoundedRange(rangeHeader, fileSizeBytes) {
  const knownSize = Number(fileSizeBytes || 0);
  if (typeof rangeHeader === 'string' && rangeHeader.trim()) {
    const match = /^bytes=(\d+)-(\d*)$/i.exec(rangeHeader.trim());
    if (match) {
      const start = Number(match[1]);
      const reqEnd = match[2] ? Number(match[2]) : null;
      if (!Number.isFinite(start) || start < 0) {
        return { rangeNotSatisfiable: true, totalSize: knownSize };
      }
      if (knownSize > 0 && start >= knownSize) {
        return { rangeNotSatisfiable: true, totalSize: knownSize };
      }
      const maxWindowEnd = start + STREAM_MAX_CHUNK_BYTES - 1;
      const capByFile = knownSize > 0 ? knownSize - 1 : maxWindowEnd;
      const end =
        reqEnd !== null && Number.isFinite(reqEnd) && reqEnd >= start
          ? Math.min(reqEnd, maxWindowEnd, capByFile)
          : Math.min(maxWindowEnd, capByFile);
      return { header: `bytes=${start}-${end}`, start, end };
    }
    return { header: rangeHeader.trim() };
  }

  const defaultEnd =
    knownSize > 0 ? Math.min(STREAM_MAX_CHUNK_BYTES - 1, knownSize - 1) : STREAM_MAX_CHUNK_BYTES - 1;
  return { header: `bytes=0-${defaultEnd}`, start: 0, end: defaultEnd };
}

function buildAssetsByMovieMap(assets = []) {
  const map = new Map();
  for (const asset of assets) {
    if (!asset?.movieId) continue;
    const list = map.get(asset.movieId) || [];
    list.push(asset);
    map.set(asset.movieId, list);
  }
  for (const [movieId, list] of map.entries()) {
    map.set(movieId, sortAssetsByQuality(list));
  }
  return map;
}

function findDeliveredVariant(userDelivery, assetId) {
  if (!userDelivery) return null;
  const variants = Array.isArray(userDelivery.deliveredVariants) ? userDelivery.deliveredVariants : [];
  const exact = variants.find((v) => v.assetId === assetId && Number(v.deliveredMessageId || 0) > 0);
  if (exact) return exact;
  if (
    userDelivery.state === 'DELIVERED' &&
    userDelivery.assetId === assetId &&
    Number(userDelivery.deliveredMessageId || 0) > 0
  ) {
    return {
      assetId,
      telegramChannelId: userDelivery.telegramChannelId,
      deliveredMessageId: userDelivery.deliveredMessageId
    };
  }
  return null;
}

function mapMovieForClient(movie, favSet, deliveryMap, assetsByMovie = new Map()) {
  const delivery = deliveryMap.get(movie.publicId);
  const linkedAssets = assetsByMovie.get(movie.publicId) || [];
  const videoQualities = linkedAssets.map((a) => mapAssetQualitySummary(a, delivery));
  let availability = 'AVAILABLE_IN_CHANNEL';
  if (movie.status === 'UNAVAILABLE' || movie.status === 'DRAFT') {
    availability = 'UNAVAILABLE';
  } else if (delivery?.state === 'QUEUED' || delivery?.state === 'DELIVERING') {
    availability = 'DELIVERY_PENDING';
  }

  return {
    id: movie.publicId,
    title: movie.title,
    originalTitle: movie.originalTitle || movie.title,
    synopsis: movie.synopsis || '',
    releaseYear: movie.releaseYear || 2025,
    releaseDateDisplay: movie.releaseDate || String(movie.releaseYear || ''),
    runtimeMinutes: movie.runtimeMinutes || 0,
    genres: movie.genres || [],
    language: movie.language || 'English',
    ageRating: movie.ageRating || 'NR',
    ratingOutOfFive: Number(movie.rating || 0),
    ratingSource: movie.ratingSource || 'TMDB',
    posterUrl: movie.posterUrl || null,
    backdropUrl: movie.backdropUrl || null,
    trailerUrl: movie.trailerUrl || null,
    availability,
    isFavorite: favSet.has(movie.publicId),
    isFeatured: Boolean(movie.isFeatured),
    cast: movie.cast || [],
    director: movie.director || '',
    telegramChannelId: delivery?.state === 'DELIVERED' ? delivery.telegramChannelId || null : null,
    deliveredMessageId: delivery?.state === 'DELIVERED' ? delivery.deliveredMessageId || null : null,
    videoQualities
  };
}

export function createMoviesRouter(env, store) {
  const router = Router();
  const optionalUser = optionalUserAuth(env, store);
  const requireUser = requireUserAuth(env, store);

  async function loadUserMovieContext(user) {
    const assetsPromise = store.listMovieAssets ? store.listMovieAssets() : Promise.resolve([]);
    if (!user) {
      const assets = await assetsPromise;
      return { favSet: new Set(), deliveryMap: new Map(), assetsByMovie: buildAssetsByMovieMap(assets) };
    }
    const [favs, deliveries, assets] = await Promise.all([
      store.listFavorites(user.publicId),
      store.listUserDeliveries(user.publicId),
      assetsPromise
    ]);
    return {
      favSet: new Set(favs.map((f) => f.movieId)),
      deliveryMap: new Map(deliveries.map((d) => [d.movieId, d])),
      assetsByMovie: buildAssetsByMovieMap(assets)
    };
  }

  async function ensureVariantDelivered({ userId, movie, asset, userDelivery }) {
    const existingVariant = findDeliveredVariant(userDelivery, asset.publicId);
    if (existingVariant) {
      return { userDelivery, deliveredVariant: existingVariant };
    }
    if (!env.telegramBotToken || !asset.sourceChatId || !asset.sourceMessageId) {
      return { userDelivery, deliveredVariant: null };
    }
    const channel = await store.getTelegramChannel(userId);
    if (channel?.status !== 'CONNECTED' || !channel.telegramChannelId) {
      return { userDelivery, deliveredVariant: null };
    }
    try {
      const qLabel = normalizeQualityLabel(asset.qualityLabel);
      const copied = await callTelegramBotApi(
        'copyMessage',
        {
          chat_id: channel.telegramChannelId,
          from_chat_id: asset.sourceChatId,
          message_id: asset.sourceMessageId,
          caption: `${movie.title} (${movie.releaseYear || 2025}) [${qLabel}]`
        },
        env
      );
      const msgId = Number(copied?.message_id || 0);
      const prevVariants = Array.isArray(userDelivery?.deliveredVariants)
        ? userDelivery.deliveredVariants.filter((v) => v.assetId !== asset.publicId)
        : [];
      const nextVariant =
        msgId > 0
          ? {
              assetId: asset.publicId,
              qualityLabel: qLabel,
              telegramChannelId: channel.telegramChannelId,
              deliveredMessageId: msgId,
              deliveredAt: new Date()
            }
          : null;
      const deliveredVariants = nextVariant ? [...prevVariants, nextVariant] : prevVariants;
      const updated = await store.upsertDelivery({
        userId,
        movieId: movie.publicId,
        assetId: asset.publicId,
        telegramChannelId: channel.telegramChannelId,
        state: 'DELIVERED',
        deliveredMessageId: msgId || null,
        deliveredVariants,
        lastError: ''
      });
      return { userDelivery: updated, deliveredVariant: nextVariant };
    } catch {
      return { userDelivery, deliveredVariant: null };
    }
  }

  router.get('/movies', optionalUser, async (req, res, next) => {
    try {
      const { genre, year, minRating, sort, availableOnly, q } = req.query;
      const movies = await store.listMovies({
        status: 'PUBLISHED',
        genre: typeof genre === 'string' ? genre : undefined,
        year: typeof year === 'string' ? year : undefined,
        minRating: typeof minRating === 'string' && minRating ? Number(minRating) : undefined,
        query: typeof q === 'string' ? q : undefined
      });

      const { favSet, deliveryMap, assetsByMovie } = await loadUserMovieContext(req.user);
      let mapped = movies.map((m) => mapMovieForClient(m, favSet, deliveryMap, assetsByMovie));

      if (availableOnly === 'true') {
        mapped = mapped.filter((m) => m.availability === 'AVAILABLE_IN_CHANNEL');
      }
      if (sort === 'TOP_RATED') {
        mapped.sort((a, b) => b.ratingOutOfFive - a.ratingOutOfFive);
      } else if (sort === 'LATEST') {
        mapped.sort((a, b) => b.releaseYear - a.releaseYear);
      }

      return res.status(200).json({ movies: mapped, total: mapped.length });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/search', optionalUser, async (req, res, next) => {
    try {
      const q = typeof req.query.q === 'string' ? req.query.q : '';
      const movies = await store.listMovies({ status: 'PUBLISHED', query: q });
      const { favSet, deliveryMap, assetsByMovie } = await loadUserMovieContext(req.user);
      const mapped = movies.map((m) => mapMovieForClient(m, favSet, deliveryMap, assetsByMovie));
      return res.status(200).json({ movies: mapped, query: q });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/recommendations', optionalUser, async (req, res, next) => {
    try {
      const movies = await store.listMovies({ status: 'PUBLISHED' });
      const prefs = req.user ? await store.getPreferences(req.user.publicId) : {};
      const favorites = req.user ? await store.listFavorites(req.user.publicId) : [];
      const progress = req.user ? await store.listWatchProgress(req.user.publicId) : [];

      const ranked = computeRecommendations({
        movies,
        preferences: prefs,
        favorites,
        watchProgress: progress
      });

      const { favSet, deliveryMap, assetsByMovie } = await loadUserMovieContext(req.user);
      return res.status(200).json({
        movies: ranked.map((m) => mapMovieForClient(m, favSet, deliveryMap, assetsByMovie))
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/movies/:id', optionalUser, async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.id);
      if (!movie || movie.status === 'ARCHIVED' || movie.status === 'DRAFT') {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not found.'));
      }
      const { favSet, deliveryMap, assetsByMovie } = await loadUserMovieContext(req.user);
      const all = await store.listMovies({ status: 'PUBLISHED' });
      const related = all
        .filter((m) => m.publicId !== movie.publicId && (m.genres || []).some((g) => (movie.genres || []).includes(g)))
        .slice(0, 8)
        .map((m) => mapMovieForClient(m, favSet, deliveryMap, assetsByMovie));

      return res.status(200).json({
        movie: mapMovieForClient(movie, favSet, deliveryMap, assetsByMovie),
        related
      });
    } catch (err) {
      return next(err);
    }
  });

  router.get('/movies/:id/download-manifest', requireUser, async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.id);
      if (!movie || movie.status !== 'PUBLISHED') {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not available.'));
      }
      const allAssets = store.findAssetsForMovie
        ? await store.findAssetsForMovie(movie.publicId)
        : [await store.findAssetForMovie(movie.publicId)].filter(Boolean);
      if (allAssets.length === 0) {
        return next(new ApiError(404, 'ASSET_NOT_FOUND', 'No Telegram media file linked to this movie yet.'));
      }

      const requestedAssetId = typeof req.query.assetId === 'string' ? req.query.assetId.trim() : '';
      const requestedQuality = typeof req.query.quality === 'string' ? req.query.quality.trim() : '';
      const asset = pickPreferredAsset(allAssets, {
        assetId: requestedAssetId,
        quality: requestedQuality
      });

      const deliveries = await store.listUserDeliveries(req.user.publicId);
      let userDelivery = deliveries.find((d) => d.movieId === movie.publicId);

      const { userDelivery: updatedDelivery, deliveredVariant } = await ensureVariantDelivered({
        userId: req.user.publicId,
        movie,
        asset,
        userDelivery
      });
      userDelivery = updatedDelivery;

      const selectedQuality = normalizeQualityLabel(asset.qualityLabel);
      const qualities = sortAssetsByQuality(allAssets).map((a) => mapAssetQualitySummary(a, userDelivery));
      const streamParams = new URLSearchParams({ assetId: asset.publicId });

      return res.status(200).json({
        movieId: movie.publicId,
        assetId: asset.publicId,
        selectedQuality,
        fileName: asset.fileName || `${movie.publicId}.mp4`,
        mimeType: asset.mimeType || 'video/mp4',
        fileSizeBytes: asset.fileSizeBytes || 0,
        sha256Checksum: asset.sha256Checksum || '',
        streamUrl: `${env.apiBaseUrl}/movies/${encodeURIComponent(movie.publicId)}/stream?${streamParams.toString()}`,
        telegramChannelId: deliveredVariant?.telegramChannelId || userDelivery?.telegramChannelId || '',
        deliveredMessageId: Number(deliveredVariant?.deliveredMessageId || 0),
        deliveryState: deliveredVariant ? 'DELIVERED' : userDelivery?.state || 'CATALOGUE_ONLY',
        qualities
      });
    } catch (err) {
      return next(err);
    }
  });

  /**
   * Authenticated HTTP Byte-Range proxy from Telegram Bot file URL (for <=20MB bot-accessible files)
   * bounded to 2 MB chunks per request so serverless payload limits are never exceeded.
   */
  router.get('/movies/:id/stream', requireUser, async (req, res, next) => {
    try {
      const movie = await store.findMovieById(req.params.id);
      if (!movie || movie.status !== 'PUBLISHED') {
        return next(new ApiError(404, 'MOVIE_NOT_FOUND', 'Movie not available for streaming.'));
      }

      const allAssets = store.findAssetsForMovie
        ? await store.findAssetsForMovie(movie.publicId)
        : [await store.findAssetForMovie(movie.publicId)].filter(Boolean);
      const requestedAssetId = typeof req.query.assetId === 'string' ? req.query.assetId.trim() : '';
      const requestedQuality = typeof req.query.quality === 'string' ? req.query.quality.trim() : '';
      const asset = pickPreferredAsset(allAssets, {
        assetId: requestedAssetId,
        quality: requestedQuality
      });
      const deliveries = await store.listUserDeliveries(req.user.publicId);
      const userDelivery = deliveries.find((d) => d.movieId === movie.publicId);

      if (asset) {
        await ensureVariantDelivered({
          userId: req.user.publicId,
          movie,
          asset,
          userDelivery
        });
      }

      if (!asset || !asset.fileId) {
        return next(new ApiError(404, 'ASSET_NOT_FOUND', 'No Telegram media asset linked to this movie.'));
      }

      if (Number(asset.fileSizeBytes || 0) > TELEGRAM_BOT_API_MAX_BYTES) {
        return next(
          new ApiError(
            413,
            'TELEGRAM_FILE_TOO_LARGE_FOR_BOT_PROXY',
            'Files over 20 MB require Direct Telegram Streaming (TDLib) on the device.'
          )
        );
      }

      const boundedRange = resolveBoundedRange(req.headers.range, asset.fileSizeBytes);
      if (boundedRange.rangeNotSatisfiable) {
        if (boundedRange.totalSize > 0) {
          res.setHeader('Content-Range', `bytes */${boundedRange.totalSize}`);
        }
        return res.status(416).end();
      }

      let fileUrl;
      try {
        fileUrl = await getTelegramBotFileUrl(asset.fileId, env);
      } catch (botErr) {
        const msg = String(botErr?.message || '').toLowerCase();
        if (msg.includes('file is too big')) {
          return next(
            new ApiError(
              413,
              'TELEGRAM_FILE_TOO_LARGE_FOR_BOT_PROXY',
              'Files over 20 MB require Direct Telegram Streaming (TDLib) on the device.'
            )
          );
        }
        throw botErr;
      }

      const upstreamHeaders = {};
      if (boundedRange.header) {
        upstreamHeaders.Range = boundedRange.header;
      }

      const upstreamRes = await fetch(fileUrl, { headers: upstreamHeaders });
      if (!upstreamRes.ok && upstreamRes.status !== 206) {
        return next(new ApiError(502, 'STREAM_UPSTREAM_FAILED', `Upstream stream responded ${upstreamRes.status}`));
      }

      res.status(upstreamRes.status);
      res.setHeader('Content-Type', asset.mimeType || 'video/mp4');
      res.setHeader('Accept-Ranges', 'bytes');
      const contentLength = upstreamRes.headers.get('content-length');
      const contentRange = upstreamRes.headers.get('content-range');
      if (contentLength) res.setHeader('Content-Length', contentLength);
      if (contentRange) res.setHeader('Content-Range', contentRange);

      if (!upstreamRes.body) {
        return res.end();
      }
      const reader = upstreamRes.body.getReader();
      while (true) {
        const { done, value } = await reader.read();
        if (done) break;
        res.write(Buffer.from(value));
      }
      return res.end();
    } catch (err) {
      return next(err);
    }
  });

  return router;
}
