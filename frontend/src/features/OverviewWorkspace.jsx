import { Icon } from '../components/Icon';
import { StatusPill } from '../components/StatusPill';
import { asArray, formatDate, organizationId, organizationName, purposeMetadata, purposeOf } from '../utils';

const PENDING_CONSENT_STATES = ['PENDING', 'REQUESTED', 'CONSENT_PENDING'];
const BLOCKED_STATES = ['DENIED', 'EXPIRED', 'REVOKED'];

function countBy(items, states) {
  return items.filter((item) => states.includes(item.status)).length;
}

function buildPendingActions(user, transfers, consents, chain) {
  if (user.role === 'PATIENT') {
    const count = countBy(consents, PENDING_CONSENT_STATES);
    return count ? [{ id: 'patient-consent', icon: 'file-check-2', title: `${count} consent ${count === 1 ? 'decision needs' : 'decisions need'} review`, detail: 'Confirm who is requesting access, why, and what information is included.', section: 'consents' }] : [];
  }
  if (user.role === 'SYSTEM_AUDITOR') {
    const chainValid = chain?.valid ?? chain?.chainValid ?? chain?.verified;
    return chainValid === false
      ? [{ id: 'chain', icon: 'alert-circle', title: 'Audit-chain verification needs attention', detail: 'Review the first invalid event and supporting technical detail.', section: 'audit' }]
      : [{ id: 'audit', icon: 'scroll-text', title: 'Review the latest exchange evidence', detail: 'Inspect actor, action, consent, outcome, and correlation details.', section: 'audit' }];
  }
  const outgoing = transfers.filter((item) => String(organizationId(item, 'sender')) === String(user.organizationId));
  const incoming = transfers.filter((item) => String(organizationId(item, 'recipient')) === String(user.organizationId));
  const approved = outgoing.filter((item) => ['APPROVED', 'FHIR_VALIDATED'].includes(item.status)).length;
  const delivered = incoming.filter((item) => item.status === 'DELIVERED').length;
  return [
    approved && { id: 'validate', icon: 'badge-check', title: `${approved} approved ${approved === 1 ? 'request is' : 'requests are'} ready for validation`, detail: 'Validate the scoped FHIR Bundle before delivery.', section: 'validation' },
    delivered && { id: 'received', icon: 'inbox', title: `${delivered} delivered ${delivered === 1 ? 'package is' : 'packages are'} ready for access review`, detail: 'Confirm consent and integrity evidence before viewing.', section: 'received' },
  ].filter(Boolean);
}

export function OverviewWorkspace({ user, transfers = [], consents = [], chain, audits = [], organizations = [], onNavigate }) {
  const pendingConsents = countBy(consents, PENDING_CONSENT_STATES);
  const approvedConsents = countBy(consents, ['APPROVED']);
  const delivered = countBy(transfers, ['DELIVERED', 'ACCESSED']);
  const blocked = countBy(transfers, BLOCKED_STATES);
  if (user.role === 'PATIENT') {
    return (
      <PatientOverview
        consents={consents}
        organizations={organizations}
        pendingConsents={pendingConsents}
        approvedConsents={approvedConsents}
        onNavigate={onNavigate}
      />
    );
  }
  if (user.role === 'SYSTEM_AUDITOR') {
    return <AuditorOverview transfers={transfers} chain={chain} audits={audits} onNavigate={onNavigate} />;
  }
  const recent = [...transfers]
    .sort((left, right) => new Date(right.updatedAt || right.createdAt || 0) - new Date(left.updatedAt || left.createdAt || 0))
    .slice(0, 5);
  const pendingActions = buildPendingActions(user, transfers, consents, chain);
  const secondaryActions = pendingActions.slice(1);
  const nextAction = pendingActions[0] || {
    title: user.role === 'PATIENT' ? 'No consent decisions are pending' : user.role === 'SYSTEM_AUDITOR' ? 'Audit evidence is ready for review' : 'Create a scoped transfer request',
    detail: user.role === 'PATIENT' ? 'New patient-directed requests will appear in Consent decisions.' : user.role === 'SYSTEM_AUDITOR' ? 'Use Audit records for the latest read-only evidence.' : 'Define the appropriate synthetic data scope and request consent.',
    section: user.role === 'PATIENT' ? 'consents' : user.role === 'SYSTEM_AUDITOR' ? 'audit' : 'transfers',
    icon: user.role === 'PATIENT' ? 'file-check-2' : user.role === 'SYSTEM_AUDITOR' ? 'scroll-text' : 'send',
  };
  const lifecycle = [
    ['Consent pending', countBy(transfers, ['REQUESTED', 'CONSENT_PENDING', 'PENDING'])],
    ['Approved', countBy(transfers, ['APPROVED'])],
    ['Validated or encrypted', countBy(transfers, ['FHIR_VALIDATED', 'ENCRYPTED'])],
    ['Delivered or accessed', delivered],
    ['Blocked', blocked],
  ];
  const consentDistribution = [
    ['Consent pending', pendingConsents],
    ['Approved', approvedConsents],
    ['Denied', countBy(consents, ['DENIED'])],
    ['Expired', countBy(consents, ['EXPIRED'])],
    ['Revoked', countBy(consents, ['REVOKED'])],
  ];

  return (
    <div className="workspace-stack">
      <section className="metric-summary" aria-label="Exchange summary">
        <article><span><Icon name="send" /></span><div><strong>{transfers.length}</strong><small>Visible transfers</small></div></article>
        <article><span><Icon name="file-check-2" /></span><div><strong>{pendingConsents}</strong><small>Consent decisions pending</small></div></article>
        <article><span><Icon name="inbox" /></span><div><strong>{delivered}</strong><small>Delivered or accessed</small></div></article>
        <article><span><Icon name="shield-check" /></span><div><strong>{blocked}</strong><small>Denied, expired, or revoked</small></div></article>
      </section>

      <section className="panel next-action" aria-labelledby="next-action-title">
        <span className="next-action__icon"><Icon name={nextAction.icon} size={22} /></span>
        <div><p className="eyebrow">Primary next action</p><h2 id="next-action-title">{nextAction.title}</h2><p>{nextAction.detail}</p></div>
        <button className="button button--primary" type="button" onClick={() => onNavigate(nextAction.section)}>Open {nextAction.section === 'consents' ? 'consent decisions' : nextAction.section === 'audit' ? 'audit records' : nextAction.section === 'validation' ? 'FHIR validation' : nextAction.section === 'received' ? 'received packages' : 'transfer requests'}</button>
      </section>

      <div className={`overview-grid ${secondaryActions.length === 0 ? 'overview-grid--summary' : ''}`}>
        {secondaryActions.length > 0 && <section className="panel" aria-labelledby="pending-actions-title">
          <div className="section-heading"><div><p className="eyebrow">Additional work</p><h2 id="pending-actions-title">Other actions</h2></div></div>
          <ul className="action-list">{secondaryActions.map((action) => <li key={action.id}><Icon name={action.icon} /><div><strong>{action.title}</strong><span>{action.detail}</span></div><button type="button" className="button button--secondary button--compact" onClick={() => onNavigate(action.section)}>Open</button></li>)}</ul>
        </section>}
        <section className="panel" aria-labelledby="consent-distribution-title">
          <div className="section-heading"><div><p className="eyebrow">Consent state</p><h2 id="consent-distribution-title">Consent distribution</h2></div></div>
          <ul className="distribution-list">{consentDistribution.map(([label, count]) => <li key={label}><span>{label}</span><strong>{count}</strong></li>)}</ul>
        </section>
        <section className="panel" aria-labelledby="lifecycle-summary-title">
          <div className="section-heading"><div><p className="eyebrow">Transfer lifecycle</p><h2 id="lifecycle-summary-title">Lifecycle summary</h2></div></div>
          <ul className="distribution-list">{lifecycle.map(([label, count]) => <li key={label}><span>{label}</span><strong>{count}</strong></li>)}</ul>
        </section>
      </div>

      <section className="panel" aria-labelledby="recent-activity-title">
        <div className="section-heading"><div><p className="eyebrow">Current activity</p><h2 id="recent-activity-title">Recent transfer activity</h2><p>Five most recently updated transfers visible to this role.</p></div></div>
        {recent.length === 0 ? <p className="muted">No transfer activity is visible to this role yet.</p> : (
          <div className="table-scroll" role="region" aria-label="Recent transfer activity" tabIndex="0">
            <table className="data-table"><caption className="sr-only">Recent transfer activity, sorted by most recent update</caption><thead><tr><th scope="col">Patient</th><th scope="col">Purpose</th><th scope="col">Requester</th><th scope="col">Recipient</th><th scope="col">Updated</th><th scope="col">Status</th></tr></thead><tbody>
              {recent.map((transfer) => <tr key={transfer.id}><th scope="row" data-label="Patient">{transfer.patientName || transfer.patient?.displayName || 'Synthetic patient'}</th><td data-label="Purpose">{purposeMetadata(purposeOf(transfer)).label}</td><td data-label="Requester">{organizationName(transfer, 'sender')}</td><td data-label="Recipient">{organizationName(transfer, 'recipient')}</td><td data-label="Updated">{formatDate(transfer.updatedAt || transfer.createdAt)}</td><td data-label="Status"><StatusPill status={transfer.status} /></td></tr>)}
            </tbody></table>
          </div>
        )}
      </section>
    </div>
  );
}

function PatientOverview({ consents, organizations, pendingConsents, approvedConsents, onNavigate }) {
  const deniedOrRevoked = countBy(consents, ['DENIED', 'EXPIRED', 'REVOKED']);
  const recent = [...consents]
    .sort((left, right) => new Date(right.updatedAt || right.createdAt || 0) - new Date(left.updatedAt || left.createdAt || 0))
    .slice(0, 5);
  const next = pendingConsents > 0
    ? {
      title: `${pendingConsents} ${pendingConsents === 1 ? 'request needs' : 'requests need'} your decision`,
      detail: 'Review the requester, recipient, reason, information categories, and permission dates before deciding.',
    }
    : {
      title: 'No consent decisions need attention',
      detail: 'New requests will appear here and in Consent decisions. Existing decisions remain available for review.',
    };

  return (
    <div className="workspace-stack patient-overview">
      <section className="metric-summary metric-summary--patient" aria-label="Your consent summary">
        <article><span><Icon name="file-check-2" /></span><div><strong>{pendingConsents}</strong><small>Need your decision</small></div></article>
        <article><span><Icon name="check-circle-2" /></span><div><strong>{approvedConsents}</strong><small>Currently approved</small></div></article>
        <article><span><Icon name="shield-check" /></span><div><strong>{deniedOrRevoked}</strong><small>Denied, expired, or revoked</small></div></article>
      </section>

      <section className="panel next-action patient-next-action" aria-labelledby="patient-next-action-title">
        <span className="next-action__icon"><Icon name="user-round" size={22} /></span>
        <div><p className="eyebrow">Your next step</p><h2 id="patient-next-action-title">{next.title}</h2><p>{next.detail}</p></div>
        <button className="button button--primary" type="button" onClick={() => onNavigate('consents')}>{pendingConsents ? 'Review consent requests' : 'View consent decisions'}</button>
      </section>

      <div className="patient-overview-grid">
        <section className="panel" aria-labelledby="patient-control-title">
          <div className="section-heading"><div><p className="eyebrow">Patient-directed control</p><h2 id="patient-control-title">What your decision controls</h2></div></div>
          <ol className="patient-guidance-list">
            <li><span>1</span><div><strong>Who may exchange information</strong><p>The request names both the organization asking and the organization that would receive it.</p></div></li>
            <li><span>2</span><div><strong>Why and what may be shared</strong><p>The purpose, allowed actions, and clinical information categories are shown before you decide.</p></div></li>
            <li><span>3</span><div><strong>How long permission lasts</strong><p>Approval ends at expiration or revocation. Denial prevents delivery, and revocation blocks future access.</p></div></li>
          </ol>
        </section>
        <section className="panel" aria-labelledby="patient-state-title">
          <div className="section-heading"><div><p className="eyebrow">Decision history</p><h2 id="patient-state-title">Consent states</h2></div></div>
          <ul className="distribution-list">
            <li><span>Needs decision</span><strong>{pendingConsents}</strong></li>
            <li><span>Approved</span><strong>{approvedConsents}</strong></li>
            <li><span>Denied</span><strong>{countBy(consents, ['DENIED'])}</strong></li>
            <li><span>Expired</span><strong>{countBy(consents, ['EXPIRED'])}</strong></li>
            <li><span>Revoked</span><strong>{countBy(consents, ['REVOKED'])}</strong></li>
          </ul>
        </section>
      </div>

      <section className="panel" aria-labelledby="patient-recent-title">
        <div className="section-heading"><div><p className="eyebrow">Recent activity</p><h2 id="patient-recent-title">Recent consent requests</h2><p>Plain-language request details are shown here. Open Consent decisions for the full scope and technical evidence.</p></div></div>
        {recent.length === 0 ? <p className="muted">No consent requests are available for this synthetic patient.</p> : (
          <div className="table-scroll" role="region" aria-label="Recent patient consent requests" tabIndex="0">
            <table className="data-table data-table--patient"><caption className="sr-only">Recent patient consent requests</caption><thead><tr><th scope="col">Requester</th><th scope="col">Recipient</th><th scope="col">Purpose</th><th scope="col">Updated</th><th scope="col">Status</th></tr></thead><tbody>
              {recent.map((consent) => <tr key={consent.id}><th scope="row" data-label="Requester">{organizationName(consent, 'sender', organizations)}</th><td data-label="Recipient">{organizationName(consent, 'recipient', organizations)}</td><td data-label="Purpose">{purposeMetadata(purposeOf(consent)).label}</td><td data-label="Updated">{formatDate(consent.updatedAt || consent.createdAt)}</td><td data-label="Status"><StatusPill status={consent.status === 'PENDING' ? 'CONSENT_PENDING' : consent.status} /></td></tr>)}
            </tbody></table>
          </div>
        )}
      </section>
    </div>
  );
}

function AuditorOverview({ transfers, chain, audits, onNavigate }) {
  const events = asArray(audits).length ? asArray(audits) : asArray(chain?.events || chain?.audits);
  const denied = events.filter((event) => String(typeof event.outcome === 'string' ? event.outcome : event.outcome?.code).toUpperCase() === 'DENIED').length;
  const failures = events.filter((event) => ['FAILURE', 'TAMPERED'].includes(String(typeof event.outcome === 'string' ? event.outcome : event.outcome?.code).toUpperCase())).length;
  const chainValid = chain?.valid ?? chain?.chainValid ?? chain?.verified;
  const recent = [...events]
    .sort((left, right) => new Date(right.recordedAt || right.timestamp || right.createdAt || 0) - new Date(left.recordedAt || left.timestamp || left.createdAt || 0))
    .slice(0, 6);

  return (
    <div className="workspace-stack auditor-overview">
      <section className="read-only-banner" aria-label="Read-only auditor access">
        <span><Icon name="clipboard-check" size={21} /></span>
        <div><strong>Read-only system assurance</strong><p>This role can inspect evidence and verification results but cannot create, approve, revoke, deliver, access, or modify exchange records.</p></div>
      </section>
      <section className="metric-summary" aria-label="Audit assurance summary">
        <article><span><Icon name="scroll-text" /></span><div><strong>{events.length}</strong><small>Visible audit events</small></div></article>
        <article><span><Icon name="shield-check" /></span><div><strong>{chainValid === true ? 'Verified' : chainValid === false ? 'Failed' : '—'}</strong><small>Audit hash chain</small></div></article>
        <article><span><Icon name="x-circle" /></span><div><strong>{denied}</strong><small>Denied outcomes</small></div></article>
        <article><span><Icon name="alert-circle" /></span><div><strong>{failures}</strong><small>Failure or tamper outcomes</small></div></article>
      </section>
      <section className="panel next-action" aria-labelledby="auditor-next-action-title">
        <span className="next-action__icon"><Icon name="scroll-text" size={22} /></span>
        <div><p className="eyebrow">Evidence review</p><h2 id="auditor-next-action-title">Inspect the latest authorization and exchange evidence</h2><p>Filter by actor, organization, event type, outcome, or date, then open a record for hashes, correlation, consent, purpose, and FHIR AuditEvent data.</p></div>
        <button className="button button--primary" type="button" onClick={() => onNavigate('audit')}>Open audit records</button>
      </section>
      <section className="panel" aria-labelledby="auditor-recent-title">
        <div className="section-heading"><div><p className="eyebrow">First-view evidence</p><h2 id="auditor-recent-title">Latest recorded events</h2><p>{transfers.length} visible transfers provide the current exchange context. The six most recent audit events are shown below.</p></div><span className={`chain-state chain-state--${chainValid === true ? 'valid' : chainValid === false ? 'invalid' : 'unknown'}`}><Icon name={chainValid === true ? 'check-circle-2' : chainValid === false ? 'alert-circle' : 'info'} />{chainValid === true ? 'Hash chain verified' : chainValid === false ? 'Verification failed' : 'Status unavailable'}</span></div>
        {recent.length === 0 ? <p className="muted">No audit evidence is available for the current role-scoped view.</p> : <ul className="auditor-event-list">{recent.map((event, index) => {
          const outcome = typeof event.outcome === 'string' ? event.outcome : event.outcome?.code || 'RECORDED';
          const eventName = String(event.eventType || event.type || event.action || 'Audit event').replaceAll('_', ' ').toLowerCase().replace(/^./, (value) => value.toUpperCase());
          return <li key={event.id || event.sequence || index}><span><Icon name="scroll-text" size={17} /></span><div><strong>{eventName}</strong><small>{event.actorEmail || event.actor?.displayName || event.actor?.email || 'System process'} · {formatDate(event.recordedAt || event.timestamp || event.createdAt)}</small></div><StatusPill status={outcome} /></li>;
        })}</ul>}
      </section>
    </div>
  );
}
