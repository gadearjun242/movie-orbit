/**
 * Aggregates MovieOrbit platform analytics with 30s/25% valid-view threshold,
 * 24-hour unique viewer deduplication, genre rankings, and ad CTR.
 */
export function isValidMovieView(event) {
  if (event.eventType === 'WATCH_COMPLETE') return true;
  if (event.eventType === 'WATCH_HEARTBEAT' || event.eventType === 'MOVIE_VIEW') {
    return (Number(event.watchedMs) || 0) >= 30_000 || (Number(event.completionPercent) || 0) >= 25;
  }
  return false;
}

export function buildDashboardAnalytics({
  users = [],
  movies = [],
  analyticsEvents = [],
  adEvents = [],
  userPreferences = [],
  fromDate = null,
  toDate = null
}) {
  const fromTs = fromDate ? new Date(fromDate).getTime() : 0;
  const toTs = toDate ? new Date(toDate).getTime() : Number.MAX_SAFE_INTEGER;

  const filteredEvents = analyticsEvents.filter((e) => {
    const ts = new Date(e.occurredAt || e.createdAt || Date.now()).getTime();
    return ts >= fromTs && ts <= toTs;
  });

  const filteredAdEvents = adEvents.filter((e) => {
    const ts = new Date(e.occurredAt || e.createdAt || Date.now()).getTime();
    return ts >= fromTs && ts <= toTs;
  });

  const movieLookup = new Map(movies.map((m) => [m.publicId, m]));
  const perMovieMap = new Map();
  const genreWatchMap = new Map();

  const ensureMovieStat = (movieId) => {
    if (!perMovieMap.has(movieId)) {
      const m = movieLookup.get(movieId);
      perMovieMap.set(movieId, {
        movieId,
        title: m?.title || movieId,
        validViews: 0,
        uniqueViewerBuckets: new Set(),
        totalWatchMs: 0,
        completions: 0,
        downloads: 0
      });
    }
    return perMovieMap.get(movieId);
  };

  let totalCompletions = 0;
  for (const ev of filteredEvents) {
    if (!ev.movieId) continue;
    const stat = ensureMovieStat(ev.movieId);
    const ts = new Date(ev.occurredAt || ev.createdAt || Date.now()).getTime();
    const dayBucket = Math.floor(ts / (24 * 60 * 60 * 1000));

    if (isValidMovieView(ev)) {
      stat.uniqueViewerBuckets.add(`${ev.userId}:${dayBucket}`);
      if (ev.eventType === 'MOVIE_VIEW' || ev.eventType === 'WATCH_HEARTBEAT') {
        stat.validViews += 1;
      }
    }
    if (ev.eventType === 'WATCH_HEARTBEAT' || ev.eventType === 'WATCH_COMPLETE') {
      const deltaMs = Number(ev.watchedMs) || 0;
      stat.totalWatchMs += deltaMs;
      const movieObj = movieLookup.get(ev.movieId);
      for (const genre of movieObj?.genres || []) {
        genreWatchMap.set(genre, (genreWatchMap.get(genre) || 0) + 1);
      }
    }
    if (ev.eventType === 'WATCH_COMPLETE') {
      stat.completions += 1;
      totalCompletions += 1;
    }
    if (ev.eventType === 'DOWNLOAD_COMPLETE') {
      stat.downloads += 1;
    }
  }

  const perMovie = Array.from(perMovieMap.values())
    .map((s) => {
      const uniqueViews = s.uniqueViewerBuckets.size;
      const denominator = Math.max(uniqueViews, s.validViews, 1);
      return {
        movieId: s.movieId,
        title: s.title,
        views: Math.max(uniqueViews, s.validViews),
        unique24hViewers: uniqueViews,
        totalWatchMinutes: Math.round(s.totalWatchMs / 60_000),
        completionRatePercent: Number(((s.completions / denominator) * 100).toFixed(1)),
        downloads: s.downloads
      };
    })
    .sort((a, b) => b.views - a.views);

  const now = Date.now();
  const activeCutoff = now - 7 * 24 * 60 * 60 * 1000;
  const activeUsers = users.filter((u) => new Date(u.lastActiveAt || u.updatedAt || 0).getTime() >= activeCutoff).length;
  const newRegistrations = users.filter((u) => new Date(u.createdAt || 0).getTime() >= activeCutoff).length;

  const impressions = filteredAdEvents.filter((e) => e.eventType === 'IMPRESSION').length;
  const clicks = filteredAdEvents.filter((e) => e.eventType === 'CLICK').length;
  const completes = filteredAdEvents.filter((e) => e.eventType === 'COMPLETE').length;
  const skips = filteredAdEvents.filter((e) => e.eventType === 'SKIP').length;

  const popularGenres = Array.from(genreWatchMap.entries())
    .map(([genre, count]) => ({ genre, count }))
    .sort((a, b) => b.count - a.count)
    .slice(0, 8);

  const interestCounts = new Map();
  for (const pref of userPreferences) {
    for (const genre of pref?.favoriteGenres || []) {
      interestCounts.set(genre, (interestCounts.get(genre) || 0) + 1);
    }
  }
  const topUserInterests = Array.from(interestCounts.entries())
    .map(([genre, count]) => ({ genre, count }))
    .sort((a, b) => b.count - a.count)
    .slice(0, 8);

  const totalViews = perMovie.reduce((acc, m) => acc + m.views, 0);
  const overallCompletionRatePercent =
    totalViews > 0 ? Number(Math.min(100, (totalCompletions / totalViews) * 100).toFixed(1)) : 0;

  return {
    users: {
      totalRegistered: users.length,
      activeLast7Days: activeUsers,
      newLast7Days: newRegistrations
    },
    engagement: {
      totalViews,
      totalWatchMinutes: perMovie.reduce((acc, m) => acc + m.totalWatchMinutes, 0),
      totalDownloads: perMovie.reduce((acc, m) => acc + m.downloads, 0),
      completionRatePercent: overallCompletionRatePercent
    },
    popularGenres,
    topUserInterests,
    popularMovies: perMovie.slice(0, 10),
    ads: {
      impressions,
      clicks,
      completes,
      skips,
      ctrPercent: impressions > 0 ? Number(((clicks / impressions) * 100).toFixed(2)) : 0
    }
  };
}
