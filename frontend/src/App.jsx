import { Dashboard } from './components/Dashboard';
import { LoginPage } from './components/LoginPage';
import { useAuth } from './auth/AuthContext';

export default function App() {
  const { user, loading, login, logout, sessionNotice } = useAuth();
  if (loading) return <main className="app-loading" role="status" aria-busy="true"><span className="spinner" /><strong>Restoring synthetic demo session</strong><span>Please wait while the authenticated role is confirmed.</span></main>;
  if (!user) return <LoginPage onLogin={login} sessionNotice={sessionNotice} />;
  return <Dashboard user={user} onLogout={logout} />;
}
