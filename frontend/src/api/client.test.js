import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, getStoredToken, storeToken } from './client';

function unauthorizedResponse(message = 'Authentication failed.') {
  return {
    status: 401,
    ok: false,
    headers: { get: () => 'application/json' },
    json: async () => ({ message }),
  };
}

describe('API unauthorized handling', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('keeps an ordinary login rejection local to the login form', async () => {
    const unauthorized = vi.fn();
    window.addEventListener('consent-aware-fhir:unauthorized', unauthorized);
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(unauthorizedResponse('Invalid credentials.')));

    await expect(api.login({ email: 'demo@example.test', password: 'wrong' }))
      .rejects.toMatchObject({ status: 401, message: 'Invalid credentials.' });
    expect(unauthorized).not.toHaveBeenCalled();

    window.removeEventListener('consent-aware-fhir:unauthorized', unauthorized);
  });

  it('clears an existing session and broadcasts protected-route expiry', async () => {
    const unauthorized = vi.fn();
    window.addEventListener('consent-aware-fhir:unauthorized', unauthorized);
    storeToken('expired-token');
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(unauthorizedResponse()));

    await expect(api.me()).rejects.toMatchObject({ status: 401 });
    expect(getStoredToken()).toBeNull();
    expect(unauthorized).toHaveBeenCalledTimes(1);

    window.removeEventListener('consent-aware-fhir:unauthorized', unauthorized);
  });
});
