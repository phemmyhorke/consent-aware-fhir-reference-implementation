import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, getStoredToken, storeToken } from '../api/client';

const AuthContext = createContext(null);

function normalizeLogin(payload) {
  return {
    token: payload?.token || payload?.accessToken || payload?.jwt,
    user: payload?.user || payload?.principal || null,
  };
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(Boolean(getStoredToken()));
  const [sessionNotice, setSessionNotice] = useState('');

  const logout = useCallback(() => {
    storeToken(null);
    setUser(null);
  }, []);

  useEffect(() => {
    const handleUnauthorized = () => {
      setSessionNotice('Your session ended. Sign in again to continue the synthetic demonstration.');
      logout();
    };
    window.addEventListener('consent-aware-fhir:unauthorized', handleUnauthorized);
    return () => window.removeEventListener('consent-aware-fhir:unauthorized', handleUnauthorized);
  }, [logout]);

  useEffect(() => {
    if (!getStoredToken()) return;
    api
      .me()
      .then(setUser)
      .catch(() => logout())
      .finally(() => setLoading(false));
  }, [logout]);

  const login = useCallback(async (email, password) => {
    setSessionNotice('');
    const result = normalizeLogin(await api.login({ email, password }));
    if (!result.token) throw new Error('The API response did not include an access token.');
    storeToken(result.token);
    const currentUser = result.user || (await api.me());
    setUser(currentUser);
    return currentUser;
  }, []);

  const value = useMemo(
    () => ({ user, loading, login, logout, sessionNotice }),
    [user, loading, login, logout, sessionNotice],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error('useAuth must be used within AuthProvider');
  return value;
}
