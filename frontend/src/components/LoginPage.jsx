import { useRef, useState } from 'react';
import {
  DEMO_ACCOUNTS,
  PRODUCT_DESCRIPTOR,
  PRODUCT_NAME,
  PRODUCT_SHORT_NAME,
  PROTOTYPE_DATE,
  PROTOTYPE_VERSION,
  SYNTHETIC_BANNER,
} from '../constants';
import { Icon } from './Icon';
import { InlineNotice } from './InlineNotice';

export function LoginPage({ onLogin, sessionNotice }) {
  const [email, setEmail] = useState('facility.a@synthetic.example');
  const [password, setPassword] = useState('demo-password');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const submittingRef = useRef(false);

  const submit = async (event) => {
    event.preventDefault();
    if (submittingRef.current) return;
    submittingRef.current = true;
    setSubmitting(true);
    setError('');
    try {
      await onLogin(email, password);
    } catch (loginError) {
      setError(loginError.message || 'Sign-in failed. Confirm that the local API is running.');
    } finally {
      submittingRef.current = false;
      setSubmitting(false);
    }
  };

  const selectDemo = (account) => {
    if (submitting) return;
    setEmail(account.email);
    setPassword(account.password);
    setError('');
  };

  return (
    <main className="login-page">
      <header className="login-header">
        <div className="wordmark" aria-label={PRODUCT_NAME}>
          <span className="wordmark__mark"><Icon name="heart-pulse" size={20} /></span>
          <span><strong>{PRODUCT_SHORT_NAME}</strong><small>{PRODUCT_DESCRIPTOR}</small></span>
        </div>
        <span className="environment-label">{PROTOTYPE_VERSION} · {PROTOTYPE_DATE}</span>
      </header>

      <section className="login-panel" aria-labelledby="sign-in-title">
        <div className="login-panel__heading">
          <span className="login-panel__icon"><Icon name="shield-check" size={24} /></span>
          <div><p className="eyebrow">Secure access</p><h1 id="sign-in-title">Sign in to the exchange</h1></div>
        </div>
        <div className="synthetic-banner synthetic-banner--login" role="status">
          <Icon name="info" size={17} />
          <strong>{SYNTHETIC_BANNER}</strong>
        </div>
        {sessionNotice && <InlineNotice tone="warning">{sessionNotice}</InlineNotice>}

        <form className="login-form" onSubmit={submit} aria-busy={submitting}>
          <label>Email<input type="email" value={email} onChange={(event) => setEmail(event.target.value)} autoComplete="username" required disabled={submitting} /></label>
          <label>Password<input type="password" value={password} onChange={(event) => setPassword(event.target.value)} autoComplete="current-password" required disabled={submitting} /></label>
          <InlineNotice tone="danger">{error}</InlineNotice>
          <button className="button button--primary button--wide" type="submit" disabled={submitting}>
            {submitting && <Icon name="loader-circle" className="spin" />}
            {submitting ? 'Signing in…' : 'Enter synthetic exchange'}
          </button>
        </form>

        <div className="demo-role-section">
          <div className="section-divider"><span>Demo role shortcuts</span></div>
          <p>Select a role to populate the synthetic credentials.</p>
          <div className="demo-accounts">
            {DEMO_ACCOUNTS.map((account) => {
              const selected = email === account.email;
              return (
                <button
                  className={`demo-account ${selected ? 'demo-account--selected' : ''}`}
                  type="button"
                  onClick={() => selectDemo(account)}
                  disabled={submitting}
                  aria-pressed={selected}
                  key={account.email}
                >
                  <span className="demo-account__avatar"><Icon name={account.icon} /></span>
                  <span><strong>{account.label}</strong><small>{account.description}</small></span>
                  <Icon name={selected ? 'check' : 'chevron-right'} size={16} />
                </button>
              );
            })}
          </div>
        </div>
      </section>
      <footer className="login-footer">{PRODUCT_NAME}</footer>
    </main>
  );
}
