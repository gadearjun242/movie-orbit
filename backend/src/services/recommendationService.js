/**
 * Computes personalized movie recommendations using genres, languages, favorites,
 * watch completion signals, ratings, popularity, and dismissal filtering.
 */
export function computeRecommendations({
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

  const favGenres = new Map();
  for (const movie of published) {
    if (favSet.has(movie.publicId) || completedSet.has(movie.publicId)) {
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

    if (usePersonalization) {
      for (const genre of movie.genres || []) {
        if (preferredGenres.has(genre)) score += 20;
        score += (favGenres.get(genre) || 0) * 8;
      }
      if (preferredLangs.has(movie.language)) {
        score += 12;
      }
      if (completedSet.has(movie.publicId)) {
        score -= 10;
      }
    }

    if (movie.isFeatured) score += 3;

    return { movie, score };
  });

  scored.sort((a, b) => b.score - a.score || (b.movie.releaseYear || 0) - (a.movie.releaseYear || 0));
  return scored.slice(0, limit).map((item) => item.movie);
}
