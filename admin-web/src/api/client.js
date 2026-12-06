const API_ROOT = (import.meta.env.VITE_API_BASE_URL || 'https://movie-orbit-seven.vercel.app').replace(/\/+$/, '');
const API_V1 = `${API_ROOT}/api/v1`;

// Admin JWT stays strictly in memory (never localStorage or sessionStorage).
let inMemoryAdminToken = '';

export function setAdminToken(token) {
  inMemoryAdminToken = typeof token === 'string' ? token : '';
}

export function getAdminToken() {
  return inMemoryAdminToken;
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
  if (!res.ok && !(path === '/ready' && res.status === 503)) {
    const msg = payload?.error?.message || `HTTP ${res.status}`;
    throw new Error(msg);
  }
  return payload;
}

export const adminApi = {
  fetchReadiness: () => apiRequest('/ready'),
  getAuthStatus: () => apiRequest('/admin/auth/status'),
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
  searchTmdb: (q) => apiRequest(`/admin/tmdb/search?q=${encodeURIComponent(q)}`),
  importTmdb: (tmdbId, opts = {}) =>
    apiRequest(`/admin/tmdb/import/${encodeURIComponent(tmdbId)}`, { method: 'POST', body: opts }),
  listAssets: () => apiRequest('/admin/assets'),
  listDeliveries: () => apiRequest('/admin/deliveries'),
  queueMovieDelivery: (movieId) =>
    apiRequest(`/admin/deliveries/${encodeURIComponent(movieId)}/queue`, { method: 'POST' }),
  listAds: () => apiRequest('/admin/ads'),
  saveAd: (body) => apiRequest('/admin/ads', { method: 'POST', body }),
  sendNotification: (body) => apiRequest('/admin/notifications', { method: 'POST', body }),
  listUsers: () => apiRequest('/admin/users'),
  listAuditLogs: () => apiRequest('/admin/audit-logs')
};
