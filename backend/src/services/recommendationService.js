/**
 * Computes personalized movie recommendations with human-readable match reasons
 * using genres, languages, favorites, watch completion signals, ratings, popularity,
 * and dismissal filtering.
 */
export function computeScoredRecommendations({
  movies = [],
  preferences = {},
  favorites = [],
  watchProgress = [],
  limit = 20
}) {
  const published = movies.filter((m) => m.status === 'PUBLISHED');
  if (published.length === 0) return [];

  const dismissedSet = new Set(preferences.dismissedMovieIds || []);
  const favSet = new Set(favorites.map((f) => f.movieId));
  const completedSet = new Set(watchProgress.filter((w) => w.completed).map((w) => w.movieId));
  const startedSet = new Set(watchProgress.filter((w) => (Number(w.positionMs) || 0) > 30_000).map((w) => w.movieId));

  const favGenres = new Map();
  let sampleSeedTitle = '';
  for (const movie of published) {
    if (favSet.has(movie.publicId) || completedSet.has(movie.publicId) || startedSet.has(movie.publicId)) {
      if (!sampleSeedTitle) sampleSeedTitle = movie.title;
      for (const genre of movie.genres || []) {
        favGenres.set(genre, (favGenres.get(genre) || 0) + 1);
      }
    }
  }

  const preferredGenres = new Set(preferences.favoriteGenres || []);
  const preferredLangs = new Set(preferences.preferredLanguages || []);
  const usePersonalization = preferences.recommendationsConsent !== false;

  const candidates = published.filter((m) => !dismissedSet.has(m.publicId));
  const pool = candidates.length > 0 ? candidates : published;

  const scored = pool.map((movie) => {
    let score = (Number(movie.rating) || 0) * 4 + Math.min(15, (Number(movie.popularity) || 0) / 10);
    const matchedGenres = [];
    let matchedPreferredLanguage = false;
    let matchedHistoryGenre = false;

    if (usePersonalization) {
      for (const genre of movie.genres || []) {
        if (preferredGenres.has(genre)) {
          score += 20;
          matchedGenres.push(genre);
        }
        const historyWeight = favGenres.get(genre) || 0;
        if (historyWeight > 0) {
          score += historyWeight * 8;
          matchedHistoryGenre = true;
          if (!matchedGenres.includes(genre)) matchedGenres.push(genre);
        }
      }
      if (preferredLangs.has(movie.language)) {
        score += 12;
        matchedPreferredLanguage = true;
      }
      if (completedSet.has(movie.publicId)) {
        score -= 10;
      }
    }

    if (movie.isFeatured) score += 3;

    let reason = 'Top-rated pick for your watchlist';
    if (matchedGenres.length > 0 && matchedHistoryGenre && sampleSeedTitle) {
      reason = `Because you liked ${sampleSeedTitle} (${matchedGenres.slice(0, 2).join(', ')})`;
    } else if (matchedGenres.length > 0) {
      reason = `Matches your interest in ${matchedGenres.slice(0, 2).join(' & ')}`;
    } else if (matchedPreferredLanguage && movie.language) {
      reason = `Recommended ${movie.language} cinema pick`;
    } else if (movie.isFeatured) {
      reason = 'Featured spotlight on MovieOrbit';
    }

    return {
      movie,
      score,
      reason,
      matchedGenres,
      alreadyWatched: completedSet.has(movie.publicId)
    };
  });

  scored.sort((a, b) => b.score - a.score || (b.movie.releaseYear || 0) - (a.movie.releaseYear || 0));
  return scored.slice(0, limit);
}

export function computeRecommendations(opts) {
  return computeScoredRecommendations(opts).map((item) => item.movie);
}

/**
 * Finds the best unfinished film from watch progress for a gentle Continue Watching nudge.
 */
export function pickContinueWatchingPrompt({ movies = [], watchProgress = [] }) {
  const movieById = new Map(
    movies.filter((m) => m.status === 'PUBLISHED').map((m) => [m.publicId, m])
  );
  const unfinished = watchProgress
    .filter((w) => {
      if (w.completed) return false;
      const pos = Number(w.positionMs) || 0;
      const dur = Number(w.durationMs) || 0;
      if (pos < 60_000) return false;
      if (dur > 0 && pos / dur >= 0.92) return false;
      return movieById.has(w.movieId);
    })
    .sort((a, b) => new Date(b.updatedAt || b.clientUpdatedAt || 0) - new Date(a.updatedAt || a.clientUpdatedAt || 0));

  if (unfinished.length === 0) return null;
  const top = unfinished[0];
  const movie = movieById.get(top.movieId);
  const pct = top.durationMs > 0 ? Math.min(95, Math.max(5, Math.round((top.positionMs / top.durationMs) * 100))) : 0;
  return { movie, progressPercent: pct };
}

