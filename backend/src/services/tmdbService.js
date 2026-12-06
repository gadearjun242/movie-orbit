import { ApiError } from '../middleware/errorHandler.js';

const TMDB_IMAGE_BASE = 'https://image.tmdb.org/t/p';

function mapTmdbMovieDetails(data) {
  const crew = data.credits?.crew || [];
  const cast = (data.credits?.cast || []).slice(0, 10).map((c) => ({
    id: String(c.id),
    name: c.name || '',
    characterName: c.character || '',
    role: 'Actor',
    profileUrl: c.profile_path ? `${TMDB_IMAGE_BASE}/w185${c.profile_path}` : ''
  }));
  const director = crew.find((c) => c.job === 'Director')?.name || '';
  const trailer = (data.videos?.results || []).find(
    (v) => v.site === 'YouTube' && (v.type === 'Trailer' || v.type === 'Teaser')
  );

  const releaseDate = data.release_date || '';
  const releaseYear = releaseDate ? Number.parseInt(releaseDate.slice(0, 4), 10) || 2025 : 2025;
  const ratingOutOfFive = data.vote_average ? Number((data.vote_average / 2).toFixed(1)) : 0;

  return {
    tmdbId: data.id,
    title: data.title || data.original_title || 'Untitled',
    originalTitle: data.original_title || data.title || '',
    synopsis: data.overview || '',
    releaseYear,
    releaseDate,
    runtimeMinutes: data.runtime || 0,
    genres: (data.genres || []).map((g) => g.name).filter(Boolean),
    language: data.original_language ? data.original_language.toUpperCase() : 'EN',
    rating: ratingOutOfFive,
    ratingSource: 'TMDB',
    popularity: Number(data.popularity || 0),
    posterUrl: data.poster_path ? `${TMDB_IMAGE_BASE}/w500${data.poster_path}` : '',
    backdropUrl: data.backdrop_path ? `${TMDB_IMAGE_BASE}/w780${data.backdrop_path}` : '',
    trailerUrl: trailer ? `https://www.youtube.com/watch?v=${trailer.key}` : '',
    director,
    cast,
    metadataRefreshedAt: new Date()
  };
}

export async function searchTmdbMovies(query, env, fetchImpl = fetch) {
  if (!env.tmdbApiKey) {
    throw new ApiError(503, 'TMDB_NOT_CONFIGURED', 'TMDB_API_KEY is not configured on the backend.');
  }
  const url = new URL(`${env.tmdbBaseUrl}/search/movie`);
  url.searchParams.set('api_key', env.tmdbApiKey);
  url.searchParams.set('query', query);
  url.searchParams.set('include_adult', 'false');

  const response = await fetchImpl(url.toString(), { headers: { Accept: 'application/json' } });
  if (!response.ok) {
    throw new ApiError(502, 'TMDB_UPSTREAM_ERROR', `TMDB search failed with HTTP ${response.status}`);
  }
  const payload = await response.json();
  return (payload.results || []).slice(0, 12).map((item) => ({
    tmdbId: item.id,
    title: item.title,
    originalTitle: item.original_title,
    releaseYear: item.release_date ? Number.parseInt(item.release_date.slice(0, 4), 10) || null : null,
    overview: item.overview || '',
    posterUrl: item.poster_path ? `${TMDB_IMAGE_BASE}/w342${item.poster_path}` : '',
    ratingOutOfFive: item.vote_average ? Number((item.vote_average / 2).toFixed(1)) : 0
  }));
}

export async function fetchTmdbMovieById(tmdbId, env, fetchImpl = fetch) {
  if (!env.tmdbApiKey) {
    throw new ApiError(503, 'TMDB_NOT_CONFIGURED', 'TMDB_API_KEY is not configured on the backend.');
  }
  const url = new URL(`${env.tmdbBaseUrl}/movie/${encodeURIComponent(String(tmdbId))}`);
  url.searchParams.set('api_key', env.tmdbApiKey);
  url.searchParams.set('append_to_response', 'credits,videos');

  const response = await fetchImpl(url.toString(), { headers: { Accept: 'application/json' } });
  if (!response.ok) {
    throw new ApiError(502, 'TMDB_UPSTREAM_ERROR', `TMDB movie fetch failed with HTTP ${response.status}`);
  }
  const data = await response.json();
  return mapTmdbMovieDetails(data);
}
