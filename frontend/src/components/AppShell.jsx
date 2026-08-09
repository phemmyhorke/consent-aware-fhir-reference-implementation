import { useEffect, useMemo, useRef, useState } from 'react';
import {
  NAVIGATION_ITEMS,
  PRODUCT_DESCRIPTOR,
  PRODUCT_NAME,
  PRODUCT_SHORT_NAME,
  PROTOTYPE_DATE,
  PROTOTYPE_VERSION,
  ROLE_PRESENTATION,
  SYNTHETIC_BANNER,
} from '../constants';
import { displayName, roleLabel } from '../utils';
import { Icon } from './Icon';

function Brand() {
  return (
    <div className="wordmark" aria-label={PRODUCT_NAME}>
      <span className="wordmark__mark"><Icon name="heart-pulse" size={20} strokeWidth={2} /></span>
      <span><strong>{PRODUCT_SHORT_NAME}</strong><small>{PRODUCT_DESCRIPTOR}</small></span>
    </div>
  );
}

function Sidebar({ activeSection, onNavigate, role, compactLayout, mobileOpen, onClose, sidebarRef }) {
  const permittedItems = NAVIGATION_ITEMS.filter((item) => item.roles.includes(role));
  const rolePresentation = ROLE_PRESENTATION[role] || ROLE_PRESENTATION.FACILITY_USER;
  const hidden = compactLayout && !mobileOpen;
  return (
    <>
      {mobileOpen && <button className="sidebar-scrim" type="button" aria-label="Close navigation" onClick={onClose} />}
      <aside
        ref={sidebarRef}
        className={`sidebar ${mobileOpen ? 'sidebar--open' : ''}`}
        aria-label="Application navigation"
        aria-hidden={hidden ? 'true' : undefined}
        inert={hidden ? '' : undefined}
      >
        <div className="sidebar__brand"><Brand /></div>
        <nav className="primary-nav" aria-label="Primary navigation">
          {permittedItems.map((item) => (
            <button
              type="button"
              className={`primary-nav__item ${activeSection === item.id ? 'primary-nav__item--active' : ''}`}
              aria-current={activeSection === item.id ? 'page' : undefined}
              key={item.id}
              onClick={() => onNavigate(item.id)}
            >
              <Icon name={item.icon} />
              <span>{item.label}</span>
            </button>
          ))}
        </nav>
        <div className="sidebar__footer">
          <Icon name={rolePresentation.icon} />
          <span><strong>{rolePresentation.workspaceLabel}</strong><small>{PROTOTYPE_VERSION} · {PROTOTYPE_DATE}</small></span>
        </div>
      </aside>
    </>
  );
}

export function AppShell({
  user,
  activeSection,
  onNavigate,
  onLogout,
  onRefresh,
  refreshing,
  children,
}) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [compactLayout, setCompactLayout] = useState(() => (
    typeof window !== 'undefined'
    && typeof window.matchMedia === 'function'
    && window.matchMedia('(max-width: 860px)').matches
  ));
  const sidebarRef = useRef(null);
  const menuButtonRef = useRef(null);
  const mainRef = useRef(null);
  const permittedItems = useMemo(
    () => NAVIGATION_ITEMS.filter((item) => item.roles.includes(user.role)),
    [user.role],
  );
  const navigationItem = useMemo(
    () => permittedItems.find((item) => item.id === activeSection) || permittedItems[0],
    [activeSection, permittedItems],
  );
  const rolePresentation = ROLE_PRESENTATION[user.role] || ROLE_PRESENTATION.FACILITY_USER;

  useEffect(() => setMobileOpen(false), [activeSection]);

  useEffect(() => {
    document.documentElement.scrollTop = 0;
    document.body.scrollTop = 0;
    mainRef.current?.focus({ preventScroll: true });
  }, [activeSection]);

  useEffect(() => {
    if (typeof window.matchMedia !== 'function') return undefined;
    const media = window.matchMedia('(max-width: 860px)');
    const updateLayout = (event) => {
      setCompactLayout(event.matches);
      if (!event.matches) setMobileOpen(false);
    };
    setCompactLayout(media.matches);
    media.addEventListener?.('change', updateLayout);
    return () => media.removeEventListener?.('change', updateLayout);
  }, []);

  useEffect(() => {
    if (!mobileOpen) return undefined;
    const previous = document.activeElement;
    const focusable = () => [...sidebarRef.current.querySelectorAll('button:not(:disabled), [href], [tabindex]:not([tabindex="-1"])')];
    focusable()[0]?.focus();
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') setMobileOpen(false);
      if (event.key === 'Tab') {
        const items = focusable();
        if (items.length === 0) return;
        const first = items[0];
        const last = items.at(-1);
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    };
    document.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('keydown', handleKeyDown);
      previous?.focus?.();
    };
  }, [mobileOpen]);

  return (
    <div className="app-shell" data-role={user.role}>
      <a className="skip-link" href="#main-content">Skip to main content</a>
      <Sidebar
        activeSection={activeSection}
        onNavigate={onNavigate}
        role={user.role}
        compactLayout={compactLayout}
        mobileOpen={mobileOpen}
        onClose={() => setMobileOpen(false)}
        sidebarRef={sidebarRef}
      />
      <div className="app-frame">
        <header className="utility-bar">
          <button ref={menuButtonRef} className="icon-button utility-bar__menu" type="button" aria-label="Open navigation" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)}>
            <Icon name="menu" />
          </button>
          <div className="utility-bar__context">
            <span className="role-context" aria-label={`${rolePresentation.label} workspace`}>
              <span className="role-context__icon"><Icon name={rolePresentation.icon} size={17} /></span>
              <span><strong>{rolePresentation.label}</strong><small>{rolePresentation.workspaceLabel}</small></span>
            </span>
          </div>
          <div className="utility-bar__actions">
            <button
              className="button button--secondary button--compact"
              type="button"
              aria-label={refreshing ? 'Refreshing application data' : 'Refresh application data'}
              onClick={onRefresh}
              disabled={refreshing}
            >
              <Icon name="refresh-cw" className={refreshing ? 'spin' : ''} />
              <span className="utility-bar__refresh-label">Refresh</span>
            </button>
            <details className="account-menu">
              <summary>
                <span className="account-menu__avatar"><Icon name={user.role === 'PATIENT' ? 'user-round' : user.role === 'SYSTEM_AUDITOR' ? 'clipboard-check' : 'hospital'} /></span>
                <span className="account-menu__identity"><strong>{displayName(user)}</strong><small>{user.organizationName || roleLabel(user.role)}</small></span>
                <Icon name="chevron-down" size={16} />
              </summary>
              <div className="account-menu__panel">
                <div><span>Signed in as</span><strong>{user.email}</strong></div>
                <div><span>Role</span><strong>{roleLabel(user.role)}</strong></div>
                {user.organizationName && <div><span>Organization</span><strong>{user.organizationName}</strong></div>}
                <button type="button" className="button button--secondary" onClick={onLogout}><Icon name="log-out" />Sign out</button>
              </div>
            </details>
          </div>
        </header>

        <div className="synthetic-banner" role="status">
          <Icon name="info" size={17} />
          <strong>{SYNTHETIC_BANNER}</strong>
        </div>

        <main ref={mainRef} className="content-area" id="main-content" tabIndex="-1">
          <header className="page-header">
            <nav aria-label="Breadcrumb"><ol><li>Clinical exchange</li><li aria-current="page">{navigationItem.label}</li></ol></nav>
            <div className="page-header__title">
              <div>
                <p className="page-header__role-label"><Icon name={rolePresentation.icon} size={15} />{rolePresentation.workspaceLabel}</p>
                <h1>{navigationItem.label}</h1>
                <p>{pageDescription(activeSection, user.role)}</p>
              </div>
            </div>
          </header>
          {children}
        </main>
      </div>
    </div>
  );
}

function pageDescription(section, role) {
  const descriptions = {
    overview: 'Monitor consent-led exchange activity and the next required actions.',
    transfers: 'Create and manage patient-directed transfer requests.',
    consents: 'Review exactly what each request permits before making a decision.',
    received: 'Access packages delivered to the signed-in organization.',
    audit: 'Review recorded exchange activity and chain-verification evidence.',
    validation: 'Inspect FHIR R4 validation results before information is delivered.',
    readiness: 'Review data quality and exchange-readiness indicators.',
  };
  const roleDescriptions = {
    PATIENT: {
      overview: 'See consent decisions that need attention and recent activity involving your synthetic record.',
      consents: 'Review the requester, recipient, purpose, scope, and dates before making a consent decision.',
      audit: 'Review the recorded activity associated with your synthetic exchange decisions.',
      readiness: 'Understand the evidence behind consent, validation, traceability, and integrity indicators.',
    },
    SYSTEM_AUDITOR: {
      overview: 'Assess authorization outcomes and audit-chain evidence without changing exchange records.',
      audit: 'Filter and inspect immutable exchange evidence, identifiers, outcomes, and FHIR AuditEvent detail.',
      readiness: 'Review evidence-based readiness measures with their qualifying numerators and denominators.',
    },
  };
  if (roleDescriptions[role]?.[section]) return roleDescriptions[role][section];
  return descriptions[section] || '';
}
