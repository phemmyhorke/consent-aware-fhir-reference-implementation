import { useId, useRef, useState } from 'react';
import { AuditTimeline } from './AuditTimeline';
import { FhirJsonViewer } from './FhirJsonViewer';
import { StatusPill } from './StatusPill';
import { StatusStepper } from './StatusStepper';
import { ValidationResults } from './ValidationResults';
import {
  displayName,
  formatDate,
  organizationName,
  purposeMetadata,
  purposeOf,
  resourceMetadata,
  resourceTypesOf,
  truncateIdentifier,
} from '../utils';

export function TransferDetail({ transfer, consent, bundle, validation, audits = [], chain, actions }) {
  const [tab, setTab] = useState('summary');
  const tabSetId = useId();
  const tabRefs = useRef([]);
  const patient = transfer.patient || { displayName: transfer.patientName };
  const purpose = purposeMetadata(purposeOf(transfer));
  const resources = resourceTypesOf(transfer);
  const consentState = consent?.status || transfer.consentStatus;
  const packageProtected = Boolean(transfer.bundleHash && transfer.deliveredAt);
  const packageAccessed = transfer.status === 'ACCESSED' || Boolean(transfer.accessedAt);
  const tabs = [
    ['summary', 'Summary'],
    ['lifecycle', 'Lifecycle'],
    ['fhir', 'FHIR data'],
    ['audit', 'Audit'],
  ];

  const handleTabKey = (event, index) => {
    let nextIndex = null;
    if (event.key === 'ArrowRight') nextIndex = (index + 1) % tabs.length;
    if (event.key === 'ArrowLeft') nextIndex = (index - 1 + tabs.length) % tabs.length;
    if (event.key === 'Home') nextIndex = 0;
    if (event.key === 'End') nextIndex = tabs.length - 1;
    if (nextIndex === null) return;
    event.preventDefault();
    setTab(tabs[nextIndex][0]);
    tabRefs.current[nextIndex]?.focus();
  };

  return (
    <div className="detail-content">
      <div className="detail-status-row"><StatusPill status={transfer.status} /><span>Transfer reference: <code>{truncateIdentifier(transfer.id)}</code></span></div>
      <div className="tabs" role="tablist" aria-label="Transfer detail sections">
        {tabs.map(([id, label], index) => <button ref={(element) => { tabRefs.current[index] = element; }} key={id} id={`${tabSetId}-tab-${id}`} type="button" role="tab" aria-selected={tab === id} aria-controls={`${tabSetId}-panel-${id}`} tabIndex={tab === id ? 0 : -1} className={tab === id ? 'tabs__active' : ''} onClick={() => setTab(id)} onKeyDown={(event) => handleTabKey(event, index)}>{label}</button>)}
      </div>

      {tab === 'summary' && <div id={`${tabSetId}-panel-summary`} role="tabpanel" aria-labelledby={`${tabSetId}-tab-summary`} className="tab-panel">
        <dl className="detail-list">
          <div><dt>Patient</dt><dd>{displayName(patient, 'Synthetic patient')}</dd></div>
          <div><dt>Purpose</dt><dd><strong>{purpose.label}</strong><small>HL7 v3 ActReason: {purpose.code}</small><span>{purpose.description}</span></dd></div>
          <div><dt>Requesting organization</dt><dd>{organizationName(transfer, 'sender')}</dd></div>
          <div><dt>Receiving organization</dt><dd>{organizationName(transfer, 'recipient')}</dd></div>
          <div><dt>Requested</dt><dd>{formatDate(transfer.createdAt)}</dd></div>
          <div><dt>Consent expires</dt><dd>{formatDate(transfer.expiresAt)}</dd></div>
        </dl>
        <section className="detail-section"><h3>Information included</h3><ul className="resource-list">{resources.map((type) => { const metadata = resourceMetadata(type); return <li key={type}><strong>{metadata.label}</strong><span>{metadata.description}</span><code>{type}</code></li>; })}</ul></section>
        {actions && <div className="detail-actions">{actions}</div>}
      </div>}

      {tab === 'lifecycle' && <div id={`${tabSetId}-panel-lifecycle`} role="tabpanel" aria-labelledby={`${tabSetId}-tab-lifecycle`} className="tab-panel"><StatusStepper status={transfer.status} /><dl className="detail-list detail-list--compact"><div><dt>Recipient organization</dt><dd>{organizationName(transfer, 'recipient')}</dd></div><div><dt>Consent state</dt><dd>{consentState ? <StatusPill status={consentState === 'PENDING' ? 'CONSENT_PENDING' : consentState} /> : 'Not recorded'}</dd></div><div><dt>FHIR validation</dt><dd>{packageProtected ? <><strong>Completed before delivery</strong><span>FHIR R4 Bundle validation passed.</span></> : 'Not yet completed'}</dd></div><div><dt>Delivered</dt><dd>{formatDate(transfer.deliveredAt)}</dd></div><div><dt>Accessed</dt><dd>{formatDate(transfer.accessedAt)}</dd></div><div><dt>Correlation ID</dt><dd><code>{truncateIdentifier(transfer.correlationId)}</code></dd></div></dl>{packageProtected && <section className="detail-section package-protection" aria-labelledby="package-protection-title"><div className="section-heading"><div><p className="eyebrow">Protected delivery</p><h3 id="package-protection-title">Encrypted and signed package evidence</h3><p>These controls are applied by the delivery workflow before the package is marked delivered.</p></div></div><dl className="protection-grid"><div><dt>Envelope protection</dt><dd><strong>AES-256-GCM</strong><span>Authenticated encryption applied</span></dd></div><div><dt>Key wrapping</dt><dd><strong>RSA-OAEP-256</strong><span>Recipient organization key used</span></dd></div><div><dt>Digital signature</dt><dd><strong>SHA-256 with RSA</strong><span>{packageAccessed ? 'Verified before authorized access' : 'Signature recorded; verification occurs on access'}</span></dd></div><div><dt>Bundle digest</dt><dd><strong>SHA-256</strong><code>{transfer.bundleHash}</code></dd></div></dl></section>}</div>}

      {tab === 'fhir' && <div id={`${tabSetId}-panel-fhir`} role="tabpanel" aria-labelledby={`${tabSetId}-tab-fhir`} className="tab-panel">
        <ValidationResults validation={validation} />
        {bundle ? <FhirJsonViewer bundle={bundle} title="Synthetic FHIR R4 bundle" /> : <p className="muted">FHIR content becomes available here after successful validation or authorized access.</p>}
      </div>}

      {tab === 'audit' && <div id={`${tabSetId}-panel-audit`} role="tabpanel" aria-labelledby={`${tabSetId}-tab-audit`} className="tab-panel"><AuditTimeline audits={audits} chain={chain} /></div>}
    </div>
  );
}
