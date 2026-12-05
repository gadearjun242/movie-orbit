const API_BASE = import.meta.env.VITE_API_BASE_URL || 'http://localhost:3000';

export async function fetchBackendReadiness() {
  const response = await fetch(`${API_BASE}/ready`, {
    headers: { Accept: 'application/json' }
  });
  if (!response.ok && response.status !== 503) {
    throw new Error(`Unexpected status ${response.status}`);
  }
  return response.json();
}
