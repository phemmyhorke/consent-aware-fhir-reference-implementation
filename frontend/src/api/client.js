const TOKEN_KEY = 'consent-aware-fhir-demo-token';
const API_BASE_URL = (import.meta.env.VITE_API_URL || '/api').replace(/\/$/, '');

export class ApiError extends Error {
  constructor(message, status, payload) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.payload = payload;
  }
}

export function getStoredToken() {
  return sessionStorage.getItem(TOKEN_KEY);
}

export function storeToken(token) {
  if (token) sessionStorage.setItem(TOKEN_KEY, token);
  else sessionStorage.removeItem(TOKEN_KEY);
}

async function parseResponse(response) {
  if (response.status === 204) return null;
  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('application/json')) return response.json();
  const text = await response.text();
  return text || null;
}

export async function request(path, options = {}) {
  const token = getStoredToken();
  const headers = new Headers(options.headers || {});
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (options.body !== undefined && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers,
    body:
      options.body === undefined || options.body instanceof FormData
        ? options.body
        : JSON.stringify(options.body),
  });
  const payload = await parseResponse(response);

  if (response.status === 401 && token && path !== '/auth/login') {
    storeToken(null);
    window.dispatchEvent(new CustomEvent('consent-aware-fhir:unauthorized'));
  }
  if (!response.ok) {
    const message = payload?.message || payload?.error || `Request failed (${response.status})`;
    throw new ApiError(message, response.status, payload);
  }
  return payload;
}

export const api = {
  login: (credentials) => request('/auth/login', { method: 'POST', body: credentials }),
  me: () => request('/auth/me'),
  organizations: () => request('/organizations'),
  patients: () => request('/patients'),
  transfers: () => request('/transfers'),
  createTransfer: (payload) => request('/transfers', { method: 'POST', body: payload }),
  consents: () => request('/consents'),
  decideConsent: (id, decision) =>
    request(`/consents/${id}/decision`, { method: 'POST', body: { decision } }),
  revokeConsent: (id) => request(`/consents/${id}/revoke`, { method: 'POST' }),
  validateAndDeliver: (id) =>
    request(`/transfers/${id}/validate-and-deliver`, {
      method: 'POST',
      body: { useSynthetic: true },
    }),
  accessTransfer: (id) => request(`/transfers/${id}/access`, { method: 'POST' }),
  transferAudits: (id) => request(`/transfers/${id}/audits`),
  auditChain: () => request('/audits/chain'),
  readiness: () => request('/dashboard/readiness'),
  resourceTypes: () => request('/fhir/resource-types'),
  resourceTypeCatalog: () => request('/fhir/resource-type-catalog'),
  validateFhir: (bundle) => request('/fhir/validate', { method: 'POST', body: { bundle } }),
};
