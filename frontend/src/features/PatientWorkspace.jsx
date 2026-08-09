import { useMemo, useState } from 'react';
import { ConfirmDialog } from '../components/ConfirmDialog';
import { ConsentTable } from '../components/ConsentTable';
import { DetailDrawer } from '../components/DetailDrawer';
import { Icon } from '../components/Icon';
import { StatusPill } from '../components/StatusPill';
import {
  asArray,
  formatDate,
  organizationName,
  purposeMetadata,
  purposeOf,
  resourceMetadata,
  splitResourceTypes,
  truncateIdentifier,
} from '../utils';

const ACTION_LABELS = {
  DISCLOSE: 'Disclose the approved synthetic information',
  ACCESS: 'Allow the receiving organization to access the delivered package',
  COLLECT: 'Collect the selected information for this exchange',
  USE: 'Use the selected information for the stated purpose',
};

export function PatientWorkspace({ consents, organizations = [], onDecision, onRevoke, isBusy = () => false }) {
  const items = asArray(consents);
  const [selectedId, setSelectedId] = useState(null);
  const [confirmation, setConfirmation] = useState(null);
  const selected = useMemo(() => items.find((item) => item.id === selectedId) || null, [items, selectedId]);

  const requestConfirmation = (type) => setConfirmation({ type, consent: selected });
  const selectedPending = ['REQUESTED', 'CONSENT_PENDING', 'PENDING'].includes(selected?.status);
  const selectedRevocable = ['APPROVED', 'FHIR_VALIDATED', 'ENCRYPTED', 'DELIVERED'].includes(selected?.status);
  const selectedBusy = selected
    ? isBusy(`consent-${selected.id}`) || isBusy(`revoke-${selected.id}`)
    : false;
  const actionKey = confirmation?.type === 'REVOKE'
    ? `revoke-${confirmation?.consent?.id}`
    : `consent-${confirmation?.consent?.id}`;

  const confirm = async () => {
    if (!confirmation || isBusy(actionKey)) return;
    const result = confirmation.type === 'REVOKE'
      ? await onRevoke(confirmation.consent.id)
      : await onDecision(confirmation.consent.id, confirmation.type);
    if (result) setConfirmation(null);
  };

  return (
    <div className="workspace-stack">
      <section className="patient-review-intro" aria-label="Consent review guidance">
        <span><Icon name="shield-check" size={21} /></span>
        <div><strong>Review before deciding</strong><p>Confirm who is asking, where the information would go, why it is needed, what is included, and when permission ends.</p></div>
      </section>
      <section className="panel" aria-labelledby="consent-title">
        <div className="section-heading"><div><p className="eyebrow">Patient-directed exchange</p><h2 id="consent-title">You control this synthetic exchange</h2><p>Open a request to answer who is asking, who will receive it, why it is needed, what is included, and how long permission lasts.</p></div></div>
        <ConsentTable consents={items} organizations={organizations} onSelect={(consent) => setSelectedId(consent.id)} />
      </section>

      <DetailDrawer
        open={Boolean(selected) && !confirmation}
        title={selected ? `Request from ${organizationName(selected, 'sender', organizations)}` : 'Consent request'}
        eyebrow="Consent review"
        onClose={() => setSelectedId(null)}
        labelledBy="consent-review-title"
        footer={selected && (
          <ConsentActions
            pending={selectedPending}
            revocable={selectedRevocable}
            busy={selectedBusy}
            onApprove={() => requestConfirmation('APPROVE')}
            onDeny={() => requestConfirmation('DENY')}
            onRevoke={() => requestConfirmation('REVOKE')}
          />
        )}
      >
        {selected && <ConsentReview consent={selected} organizations={organizations} />}
      </DetailDrawer>

      <ConfirmDialog
        open={Boolean(confirmation)}
        title={dialogContent(confirmation?.type).title}
        description={dialogContent(confirmation?.type).description}
        confirmLabel={dialogContent(confirmation?.type).label}
        tone={confirmation?.type === 'APPROVE' ? 'primary' : 'danger'}
        busy={isBusy(actionKey)}
        onConfirm={confirm}
        onCancel={() => setConfirmation(null)}
      />
    </div>
  );
}

function ConsentActions({ pending, revocable, busy, onApprove, onDeny, onRevoke }) {
  return (
    <div className="detail-actions detail-actions--footer">
      {pending && <><button className="button button--primary" type="button" disabled={busy} onClick={onApprove}>Approve request</button><button className="button button--danger" type="button" disabled={busy} onClick={onDeny}>Deny request</button></>}
      {revocable && <button className="button button--danger" type="button" disabled={busy} onClick={onRevoke}>Revoke consent</button>}
    </div>
  );
}

function ConsentReview({ consent, organizations }) {
  const purpose = purposeMetadata(purposeOf(consent));
  const { clinical: resources } = splitResourceTypes(consent);
  const actions = asArray(consent.requestedActions || consent.provisionActions || ['DISCLOSE', 'ACCESS']);

  return (
    <div className="consent-review">
      <div className="detail-status-row"><StatusPill status={consent.status === 'PENDING' ? 'CONSENT_PENDING' : consent.status} /><span>Consent reference: <code>{truncateIdentifier(consent.id)}</code></span></div>
      <section className="consent-question" aria-labelledby="consent-who-title">
        <h3 id="consent-who-title">Who is requesting and receiving the information?</h3>
        <dl className="detail-list">
          <div><dt>Requester</dt><dd>{organizationName(consent, 'sender', organizations)}</dd></div>
          <div><dt>Recipient</dt><dd>{organizationName(consent, 'recipient', organizations)}</dd></div>
        </dl>
      </section>
      <section className="consent-question" aria-labelledby="consent-why-title">
        <h3 id="consent-why-title">Why is this information requested?</h3>
        <dl className="detail-list"><div><dt>Purpose</dt><dd><strong>{purpose.label}</strong><span>{purpose.description}</span><details className="inline-disclosure"><summary>FHIR purpose coding</summary><small>HL7 v3 ActReason: {purpose.code}</small></details></dd></div></dl>
      </section>
      <section className="consent-question" aria-labelledby="consent-actions-title"><h3 id="consent-actions-title">What actions are permitted?</h3><ul className="plain-list">{actions.map((action) => <li key={action}><Icon name="check" size={17} /><span>{ACTION_LABELS[action] || String(action).replaceAll('_', ' ').toLowerCase()}</span></li>)}</ul></section>
      <section className="consent-question" aria-labelledby="consent-information-title"><h3 id="consent-information-title">What information categories are included?</h3><ul className="resource-list">{resources.map((type) => { const metadata = resourceMetadata(type); return <li key={type}><strong>{metadata.label}</strong><span>{metadata.description}</span><code>{type}</code></li>; })}</ul></section>
      <details className="technical-disclosure">
        <summary><span><Icon name="file-json-2" size={18} /></span><span><strong>FHIR and system evidence details</strong><small>Technical records added for consent, identity, and traceability</small></span><Icon name="chevron-down" size={18} /></summary>
        <section className="consent-question" aria-labelledby="consent-evidence-title">
          <h3 id="consent-evidence-title">What exchange evidence will the system add?</h3>
          <p className="muted">These records support consent, provider identity, and traceability. They are generated by the prototype and are not additional clinical categories selected by the requester.</p>
          <ul className="plain-list">
            {['Consent', 'DocumentReference', 'Organization', 'Practitioner', 'PractitionerRole', 'Provenance'].map((type) => {
              const metadata = resourceMetadata(type);
              return <li key={type}><Icon name="file-check-2" size={17} /><span><strong>{metadata.label}</strong> — {metadata.description}</span></li>;
            })}
          </ul>
          <p className="muted">The selected records are carried in a FHIR R4 Bundle. AuditEvent records are kept separately in the audit timeline.</p>
          {consentSourceReference(consent) && <dl className="detail-list detail-list--compact"><div><dt>Decision source</dt><dd><code>{consentSourceReference(consent)}</code><span>FHIR reference to the patient-facing consent decision record.</span></dd></div></dl>}
        </section>
      </details>
      <section className="consent-question" aria-labelledby="consent-dates-title">
        <h3 id="consent-dates-title">What dates and permission period apply?</h3>
        <dl className="detail-list">
          <div><dt>Clinical data period</dt><dd>{formatDate(consent.dataPeriodStart, 'No start limit specified')}<span>through {formatDate(consent.dataPeriodEnd, 'no end limit specified')}</span></dd></div>
          <div><dt>Consent effective</dt><dd>{formatDate(consent.effectiveAt || consent.effectiveDate)}</dd></div>
          <div><dt>Consent expires</dt><dd>{formatDate(consent.expiresAt || consent.expirationDate)}</dd></div>
          {(consent.verifiedAt || consent.verificationTime) && <div><dt>Decision verified</dt><dd>{formatDate(consent.verifiedAt || consent.verificationTime)}</dd></div>}
        </dl>
      </section>

      <div className="decision-explanations" aria-label="What approval, denial, and revocation mean">
        <section><Icon name="check-circle-2" /><div><h3>If you approve</h3><p>The requester may assemble only the listed synthetic categories for the stated purpose and deliver them to the named recipient until this consent expires or is revoked.</p></div></section>
        <section><Icon name="x-circle" /><div><h3>If you deny or revoke</h3><p>Denial prevents this request from being delivered. Revocation blocks future access to the package; the decision and any blocked attempt remain in the audit record.</p></div></section>
      </div>
    </div>
  );
}

function consentSourceReference(consent) {
  const source = consent.sourceReference || consent.consentSourceReference || consent.fhirSourceReference;
  if (typeof source === 'string') return source;
  return source?.reference || source?.display || '';
}

function dialogContent(type) {
  if (type === 'APPROVE') return {
    title: 'Approve this consent request?',
    description: 'Approval permits the named organizations to exchange only the displayed synthetic categories, actions, purpose, and data period until expiration or revocation.',
    label: 'Approve consent',
  };
  if (type === 'REVOKE') return {
    title: 'Revoke this consent?',
    description: 'Revocation blocks future access under this consent. Prior recorded activity remains in the audit timeline.',
    label: 'Revoke consent',
  };
  return {
    title: 'Deny this consent request?',
    description: 'Denial prevents this request from being validated, delivered, or accessed. The denial is recorded in the audit timeline.',
    label: 'Deny request',
  };
}
