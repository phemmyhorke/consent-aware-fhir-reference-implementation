import { useMemo, useState } from 'react';
import { BlockedAccess } from '../components/BlockedAccess';
import { DetailDrawer } from '../components/DetailDrawer';
import { Icon } from '../components/Icon';
import { StatusPill } from '../components/StatusPill';
import { TransferDetail } from '../components/TransferDetail';
import { TransferTable } from '../components/TransferTable';
import { bundleFrom, displayName, formatDate, organizationName, purposeMetadata, purposeOf, resourceMetadata, resourceTypesOf } from '../utils';

function resourceSummary(bundle, transfer) {
  const entries = Array.isArray(bundle?.entry) ? bundle.entry : [];
  if (entries.length) {
    const counts = new Map();
    entries.forEach((entry) => {
      const type = entry?.resource?.resourceType;
      if (type) counts.set(type, (counts.get(type) || 0) + 1);
    });
    return [...counts.entries()].map(([type, count]) => ({ type, count }));
  }
  return resourceTypesOf(transfer).map((type) => ({ type, count: null }));
}

function ReceivedPackageSummary({ transfer, consent, accessResult }) {
  const bundle = bundleFrom(accessResult);
  const resources = resourceSummary(bundle, transfer);
  const consentStatus = consent?.status || transfer.consentStatus || accessResult?.consentState;
  const previouslyAccessed = accessResult?.accessStatus === 'ACCESSED' || transfer.status === 'ACCESSED' || Boolean(transfer.accessedAt);
  const integrity = accessResult?.packageIntegrity === 'VERIFIED'
    ? 'Verified during authorized access'
    : transfer.bundleHash ? 'Integrity evidence recorded; verify on access' : 'Not yet available';
  const fhirValidation = accessResult?.fhirValidationState === 'VALID'
    ? 'FHIR R4 Bundle validation passed during access'
    : ['FHIR_VALIDATED', 'ENCRYPTED', 'DELIVERED'].includes(transfer.status) ? 'FHIR R4 Bundle validation recorded before delivery' : 'Not yet validated';

  return (
    <section className="received-summary" aria-labelledby="received-summary-title">
      <div className="section-heading"><div><p className="eyebrow">Clinical summary first</p><h3 id="received-summary-title">Received package summary</h3><p>Review the consent, integrity, validation, and included resource evidence before opening raw JSON.</p></div></div>
      <dl className="detail-list received-summary__facts">
        <div><dt>Sender</dt><dd>{organizationName(transfer, 'sender')}</dd></div>
        <div><dt>Patient</dt><dd>{displayName(transfer.patient || { displayName: transfer.patientName }, 'Synthetic patient')}</dd></div>
        <div><dt>Purpose</dt><dd><strong>{purposeMetadata(purposeOf(transfer)).label}</strong><small>HL7 {purposeMetadata(purposeOf(transfer)).code}</small></dd></div>
        <div><dt>Delivered</dt><dd>{formatDate(transfer.deliveredAt, 'Not yet delivered')}</dd></div>
        <div><dt>Consent state</dt><dd>{consentStatus ? <StatusPill status={consentStatus === 'PENDING' ? 'CONSENT_PENDING' : consentStatus} /> : 'Not available'}</dd></div>
        <div><dt>Access history</dt><dd>{previouslyAccessed ? 'Previously accessed' : 'Not yet opened'}</dd></div>
        <div><dt>Package integrity</dt><dd><strong>{integrity}</strong>{transfer.bundleHash && <small>Bundle digest evidence is present.</small>}</dd></div>
        <div><dt>FHIR validation</dt><dd><strong>{fhirValidation}</strong></dd></div>
      </dl>
      <section className="detail-section"><h3>Resources in this package</h3>{resources.length ? <ul className="resource-summary-grid">{resources.map(({ type, count }) => { const metadata = resourceMetadata(type); return <li key={type}><span><strong>{metadata.label}</strong><small>{type}</small></span><b>{count ?? 'Scoped'}</b></li>; })}</ul> : <p className="muted">Resource details become available after authorized access.</p>}</section>
    </section>
  );
}

export function FacilityBWorkspace({
  transfers,
  consents = [],
  user,
  onAccess,
  onLoadAudit,
  accessResults = {},
  auditsByTransfer = {},
  chain,
  blockedMessage,
  clearBlocked,
  isBusy = () => false,
}) {
  const [selectedId, setSelectedId] = useState(null);
  const selected = useMemo(() => transfers.find((item) => item.id === selectedId) || null, [selectedId, transfers]);
  const selectedConsent = selected
    ? consents.find((consent) => String(consent.transferId) === String(selected.id) || String(consent.id) === String(selected.consentId))
    : null;

  const openDetails = (transfer) => {
    setSelectedId(transfer.id);
    clearBlocked?.();
    onLoadAudit?.(transfer.id);
  };

  const access = async (transfer) => {
    const result = await onAccess(transfer.id);
    if (result) setSelectedId(transfer.id);
  };

  const accessButton = (transfer, full = false) => (
    <button className={`button button--primary ${full ? '' : 'button--compact'}`} type="button" disabled={isBusy(`access-${transfer.id}`)} onClick={() => access(transfer)}>
      {isBusy(`access-${transfer.id}`) && <Icon name="loader-circle" className="spin" />}
      {isBusy(`access-${transfer.id}`) ? 'Checking authorization…' : transfer.status === 'DELIVERED' ? 'Authorize & view' : 'Check access'}
    </button>
  );

  return (
    <div className="workspace-stack">
      <BlockedAccess message={blockedMessage} onDismiss={clearBlocked} />
      <section className="panel" aria-labelledby="received-title">
        <div className="section-heading"><div><p className="eyebrow">Inbound exchange</p><h2 id="received-title">Access only verified, consented packages</h2><p>Access history records earlier opens. Select the access action to check current permission. The backend verifies recipient identity, consent, signature, digest, and FHIR validity before returning content.</p></div></div>
        <TransferTable transfers={transfers} consents={consents} evidenceByTransfer={accessResults} mode="received" user={user} onSelect={openDetails} actionFor={(transfer) => accessButton(transfer)} />
      </section>

      <DetailDrawer open={Boolean(selected)} title={selected?.patientName || selected?.patient?.displayName || 'Synthetic patient package'} eyebrow="Received package" onClose={() => setSelectedId(null)} footer={selected && accessButton(selected, true)}>
        {selected && <div className="received-package-detail"><ReceivedPackageSummary transfer={selected} consent={selectedConsent} accessResult={accessResults[selected.id]} /><TransferDetail transfer={selected} consent={selectedConsent} bundle={bundleFrom(accessResults[selected.id])} audits={auditsByTransfer[selected.id] || []} chain={chain} /></div>}
      </DetailDrawer>
    </div>
  );
}
