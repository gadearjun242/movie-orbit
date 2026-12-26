const API_ROOT = (import.meta.env.VITE_API_BASE_URL || 'https://movie-orbit-seven.vercel.app').replace(/\/+$/, '');
const API_V1 = `${API_ROOT}/api/v1`;
const TOKEN_STORAGE_KEY = 'movieorbit_admin_token';

let inMemoryAdminToken = '';
let onUnauthorizedHandler = null;

try {
  const saved = typeof window !== 'undefined' && window.sessionStorage
    ? window.sessionStorage.getItem(TOKEN_STORAGE_KEY)
    : '';
  if (saved) inMemoryAdminToken = saved;
} catch {
  // Ignore sessionStorage restrictions
}

export function setAdminToken(token) {
  inMemoryAdminToken = typeof token === 'string' ? token : '';
  try {
    if (typeof window !== 'undefined' && window.sessionStorage) {
      if (inMemoryAdminToken) {
        window.sessionStorage.setItem(TOKEN_STORAGE_KEY, inMemoryAdminToken);
      } else {
        window.sessionStorage.removeItem(TOKEN_STORAGE_KEY);
      }
    }
  } catch {
    // Ignore storage quota / privacy mode errors
  }
}

export function getAdminToken() {
  return inMemoryAdminToken;
}

export function setUnauthorizedHandler(fn) {
  onUnauthorizedHandler = typeof fn === 'function' ? fn : null;
}

export function isSafeWebUrl(raw) {
  if (!raw || typeof raw !== 'string') return false;
  try {
    const parsed = new URL(raw);
    return parsed.protocol === 'https:' || parsed.protocol === 'http:';
  } catch {
    return false;
  }
}

async function apiRequest(path, options = {}) {
  const headers = {
    Accept: 'application/json',
    ...(options.body ? { 'Content-Type': 'application/json' } : {}),
    ...(inMemoryAdminToken ? { Authorization: `Bearer ${inMemoryAdminToken}` } : {}),
    ...(options.headers || {})
  };

  const url = path.startsWith('/ready') || path.startsWith('/health') ? `${API_ROOT}${path}` : `${API_V1}${path}`;
  const res = await fetch(url, {
    ...options,
    headers,
    body: options.body ? JSON.stringify(options.body) : undefined
  });

  const payload = await res.json().catch(() => ({}));
  if (res.status === 401 && !path.startsWith('/admin/auth/login') && !path.startsWith('/admin/auth/claim')) {
    setAdminToken('');
    if (onUnauthorizedHandler) onUnauthorizedHandler();
  }

  if (!res.ok && !(path === '/ready' && res.status === 503)) {
    const msg = payload?.error?.message || `HTTP ${res.status}`;
    throw new Error(msg);
  }
  return payload;
}

export const adminApi = {
  apiRoot: API_ROOT,
  fetchReadiness: () => apiRequest('/ready'),
  getAuthStatus: () => apiRequest('/admin/auth/status'),
  getMe: () => apiRequest('/admin/auth/me'),
  claimAdmin: (body) => apiRequest('/admin/auth/claim', { method: 'POST', body }),
  loginAdmin: (body) => apiRequest('/admin/auth/login', { method: 'POST', body }),
  getOverview: (from = '', to = '') => {
    const qs = new URLSearchParams();
    if (from) qs.set('from', from);
    if (to) qs.set('to', to);
    const suffix = qs.toString() ? `?${qs.toString()}` : '';
    return apiRequest(`/admin/overview${suffix}`);
  },
  listMovies: () => apiRequest('/admin/movies'),
  saveMovie: (body) => apiRequest('/admin/movies', { method: 'POST', body }),
  toggleMovieFeatured: (movieId, isFeatured) =>
    apiRequest(`/admin/movies/${encodeURIComponent(movieId)}/featured`, {
      method: 'PATCH',
      body: { isFeatured }
    }),
  notifyMovieUsers: (movieId) =>
    apiRequest(`/admin/movies/${encodeURIComponent(movieId)}/notify`, { method: 'POST' }),
  deleteMovie: (movieId) => apiRequest(`/admin/movies/${encodeURIComponent(movieId)}`, { method: 'DELETE' }),
  searchTmdb: (q) => apiRequest(`/admin/tmdb/search?q=${encodeURIComponent(q)}`),
  importTmdb: (tmdbId, opts = {}) =>
    apiRequest(`/admin/tmdb/import/${encodeURIComponent(tmdbId)}`, { method: 'POST', body: opts }),
  listAssets: () => apiRequest('/admin/assets'),
  registerAsset: (body) => apiRequest('/admin/assets', { method: 'POST', body }),
  updateAsset: (assetId, body) =>
    apiRequest(`/admin/assets/${encodeURIComponent(assetId)}`, { method: 'PATCH', body }),
  linkMovieAsset: (movieId, body) =>
    apiRequest(`/admin/movies/${encodeURIComponent(movieId)}/assets`, { method: 'POST', body }),
  unlinkMovieAsset: (movieId, assetId) =>
    apiRequest(`/admin/movies/${encodeURIComponent(movieId)}/assets/${encodeURIComponent(assetId)}`, {
      method: 'DELETE'
    }),
  setDefaultAsset: (assetId) =>
    apiRequest(`/admin/assets/${encodeURIComponent(assetId)}`, {
      method: 'PATCH',
      body: { isDefault: true }
    }),
  syncAssets: () => apiRequest('/admin/assets/sync', { method: 'POST' }),
  deleteAsset: (assetId) => apiRequest(`/admin/assets/${encodeURIComponent(assetId)}`, { method: 'DELETE' }),
  listDeliveries: () => apiRequest('/admin/deliveries'),
  queueMovieDelivery: (movieId) =>
    apiRequest(`/admin/deliveries/${encodeURIComponent(movieId)}/queue`, { method: 'POST' }),
  retryDelivery: (userId, movieId) =>
    apiRequest(`/admin/deliveries/${encodeURIComponent(userId)}/${encodeURIComponent(movieId)}/retry`, {
      method: 'POST'
    }),
  retryFailedDeliveries: () => apiRequest('/admin/deliveries/retry-failed', { method: 'POST' }),
  listAds: () => apiRequest('/admin/ads'),
  saveAd: (body) => apiRequest('/admin/ads', { method: 'POST', body }),
  deleteAd: (campaignId) => apiRequest(`/admin/ads/${encodeURIComponent(campaignId)}`, { method: 'DELETE' }),
  sendNotification: (body) => apiRequest('/admin/notifications', { method: 'POST', body }),
  getNotificationTemplates: () => apiRequest('/admin/notifications/templates'),
  getNotificationHistory: (kind = 'ALL') =>
    apiRequest(`/admin/notifications/history?kind=${encodeURIComponent(kind)}`),
  runRecommendationNotifications: (body) =>
    apiRequest('/admin/notifications/recommendations/run', { method: 'POST', body }),
  listUsers: () => apiRequest('/admin/users'),
  getUserDetail: (userId) => apiRequest(`/admin/users/${encodeURIComponent(userId)}`),
  updateUserStatus: (userId, accountStatus) =>
    apiRequest(`/admin/users/${encodeURIComponent(userId)}/status`, {
      method: 'PATCH',
      body: { accountStatus }
    }),
  deleteUser: (userId) => apiRequest(`/admin/users/${encodeURIComponent(userId)}`, { method: 'DELETE' }),
  listAuditLogs: () => apiRequest('/admin/audit-logs')
};
