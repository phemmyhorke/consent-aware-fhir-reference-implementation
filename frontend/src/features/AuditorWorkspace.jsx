import { useMemo, useState } from 'react';
import { DetailDrawer } from '../components/DetailDrawer';
import { EmptyState } from '../components/EmptyState';
import { FhirJsonViewer } from '../components/FhirJsonViewer';
import { Icon } from '../components/Icon';
import { StatusPill } from '../components/StatusPill';
import { PURPOSE_CATALOG } from '../constants';
import { asArray, dateWithin, formatDate, purposeMetadata } from '../utils';

const RESULT_LIMITS = [12, 25, 50];

function eventLabel(value) {
  return String(value || 'AUDIT_EVENT').replaceAll('_', ' ').toLowerCase().replace(/^./, (character) => character.toUpperCase()).replace(/Fhir/gi, 'FHIR');
}

function actorLabel(event) {
  if (typeof event.actor === 'string' && event.actor) return event.actor;
  return event.actor?.displayName || event.actor?.email || event.actorEmail || 'System process';
}

function auditResource(event) {
  if (event.fhirAuditEvent && typeof event.fhirAuditEvent === 'object') return event.fhirAuditEvent;
  if (!event.fhirAuditEventJson) return null;
  try {
    return JSON.parse(event.fhirAuditEventJson);
  } catch {
    return null;
  }
}

function eventCategory(event) {
  if (event.category) return event.category;
  const type = String(event.eventType || event.type || event.action || '').toUpperCase();
  if (type.includes('CONSENT')) return 'Consent';
  if (type.includes('AUTHORIZATION')) return 'Authorization';
  if (type.includes('FHIR') || type.includes('VALIDAT')) return 'FHIR validation';
  if (['ENCRYPT', 'UPLOAD', 'DELIVER', 'DECRYPT', 'DOWNLOAD', 'VIEW', 'ACCESS', 'PACKAGE'].some((value) => type.includes(value))) return 'Package exchange';
  if (type.includes('AUTHENTICAT') || type.includes('LOGIN')) return 'Authentication';
  if (type.includes('TRANSFER')) return 'Transfer';
  return event.targetType ? eventLabel(event.targetType) : 'Audit';
}

function actionLabel(event) {
  const action = event.action || auditResource(event)?.action;
  const labels = { C: 'Create', R: 'Read', U: 'Update', D: 'Delete', E: 'Execute' };
  return labels[action] || (action ? eventLabel(action) : eventLabel(event.eventType || event.type));
}

function eventTypeOf(event) {
  return String(event.eventType || event.type || 'AUDIT_EVENT');
}

function organizationIdOf(event) {
  return event.actor?.organizationId || event.actorOrganizationId || event.organizationId;
}

function purposeOfEvent(event) {
  const resource = auditResource(event);
  const raw = event.purposeOfUse
    || event.purpose
    || resource?.purposeOfEvent?.[0]?.coding?.[0]?.code
    || resource?.agent?.find((agent) => agent.purposeOfUse?.length)?.purposeOfUse?.[0]?.coding?.[0]?.code;
  if (!raw) return null;
  const normalized = Object.values(PURPOSE_CATALOG).find((purpose) => purpose.code === raw)?.value || raw;
  return purposeMetadata(normalized);
}

function authorizationDenialReason(event) {
  const outcome = String(typeof event?.outcome === 'string' ? event.outcome : event?.outcome?.code || '').toUpperCase();
  const eventType = String(event?.eventType || event?.type || '').toUpperCase();
  if (outcome !== 'DENIED' && !eventType.includes('AUTHORIZATION_DENIED')) return null;
  const evidence = [event?.reasonCode, event?.code, event?.detail, event?.description, event?.message]
    .filter(Boolean)
    .join(' ')
    .toUpperCase();
  const technicalCode = event?.reasonCode
    || event?.code
    || [event?.detail, event?.description].find((value) => /^[A-Z][A-Z0-9_]+$/.test(String(value || '')))
    || 'AUTHORIZATION_DENIED';
  if (evidence.includes('ACCESS_ORGANIZATION_MISMATCH') || evidence.includes('RECIPIENT_ORGANIZATION_MISMATCH')) {
    return {
      title: 'Access blocked because the authenticated organization is not the authorized recipient',
      code: technicalCode,
    };
  }
  if (evidence.includes('CONSENT_REVOKED')) return { title: 'Access blocked after patient consent revocation', code: technicalCode };
  if (evidence.includes('CONSENT_EXPIRED')) return { title: 'Access blocked because patient consent has expired', code: technicalCode };
  if (evidence.includes('CONSENT_DENIED')) return { title: 'Access blocked because patient consent was denied', code: technicalCode };
  return { title: 'Authorization was denied by the exchange policy', code: technicalCode };
}

export function AuditorWorkspace({ audits, chain, organizations = [], transfers = [] }) {
  const events = useMemo(
    () => asArray(audits).filter(Boolean).sort((left, right) => new Date(right.recordedAt || right.timestamp || right.createdAt || 0) - new Date(left.recordedAt || left.timestamp || left.createdAt || 0)),
    [audits],
  );
  const [selectedId, setSelectedId] = useState(null);
  const [filters, setFilters] = useState({ category: '', eventType: '', actor: '', outcome: '', organization: '', from: '', to: '' });
  const [filtersExpanded, setFiltersExpanded] = useState(() => (
    typeof window === 'undefined' || !window.matchMedia?.('(max-width: 700px)').matches
  ));
  const [limit, setLimit] = useState(RESULT_LIMITS[0]);
  const selected = events.find((event, index) => String(event.id || event.sequence || index) === String(selectedId)) || null;
  const categories = [...new Set(events.map(eventCategory).filter(Boolean))];
  const eventTypes = [...new Set(events.map(eventTypeOf).filter(Boolean))].sort();
  const outcomes = [...new Set(events.map((event) => typeof event.outcome === 'string' ? event.outcome : event.outcome?.code).filter(Boolean))];
  const organizationNames = new Map(organizations.map((organization) => [String(organization.id), organization.displayName || organization.name]));
  const organizationOptions = new Map();
  events.forEach((event) => {
    const id = organizationIdOf(event);
    const name = event.actor?.organizationName || event.organizationName || organizationNames.get(String(id));
    if (id) organizationOptions.set(String(id), name || String(id));
  });
  const filtered = events.filter((event) => {
    const outcome = typeof event.outcome === 'string' ? event.outcome : event.outcome?.code;
    const organization = organizationIdOf(event);
    const actor = `${actorLabel(event)} ${event.actorRole || event.actor?.role || ''}`.toLowerCase();
    return (!filters.category || eventCategory(event) === filters.category)
      && (!filters.eventType || eventTypeOf(event) === filters.eventType)
      && (!filters.actor || actor.includes(filters.actor.trim().toLowerCase()))
      && (!filters.outcome || outcome === filters.outcome)
      && (!filters.organization || String(organization) === filters.organization)
      && dateWithin(event.recordedAt || event.timestamp || event.createdAt, filters.from, filters.to);
  });
  const visible = filtered.slice(0, limit);
  const activeFilterCount = Object.values(filters).filter(Boolean).length;
  const chainValid = chain?.valid ?? chain?.chainValid ?? chain?.verified;
  const selectedTransfer = selected ? transfers.find((transfer) => (
    String(transfer.correlationId) === String(selected.correlationId)
    || String(transfer.id) === String(selected.targetId || selected.transferId)
  )) : null;
  const selectedConsentReference = selected?.consentId
    || selected?.consentReference
    || (String(selected?.targetType || '').toUpperCase().includes('CONSENT') ? selected?.targetId : null)
    || selectedTransfer?.consentId
    || 'Not recorded';
  const selectedPurpose = selected ? purposeOfEvent(selected) : null;
  const selectedDenialReason = selected ? authorizationDenialReason(selected) : null;
  const previousHash = selected?.previousHash || selected?.priorHash || selected?.previousEventHash || 'Not recorded';
  const currentHash = selected?.currentHash || selected?.recordHash || selected?.eventHash || selected?.hash || 'Not recorded';

  return (
    <div className="workspace-stack">
      <section className="panel" aria-labelledby="audit-records-title">
        <div className="section-heading"><div><p className="eyebrow">Read-only evidence</p><h2 id="audit-records-title">Verify exchange evidence</h2><p>Filter by category, actor, organization, outcome, or date, then inspect the full consent, purpose, hash, and correlation evidence.</p></div><div className="section-heading__badges"><span className="read-only-label"><Icon name="clipboard-check" />Read-only</span><span className={`chain-state chain-state--${chainValid === true ? 'valid' : chainValid === false ? 'invalid' : 'unknown'}`}><Icon name={chainValid === true ? 'check-circle-2' : chainValid === false ? 'alert-circle' : 'info'} />{chainValid === true ? 'Hash chain verified' : chainValid === false ? 'Verification failed' : 'Status unavailable'}</span></div></div>
        {events.length === 0 ? <EmptyState title="No audit records" description="Recorded transfer and authorization activity will appear here." icon="scroll-text" /> : <>
          <details className="filter-bar audit-filter-bar" aria-label="Filter audit records" open={filtersExpanded} onToggle={(event) => setFiltersExpanded(event.currentTarget.open)}>
            <summary className="filter-bar__summary"><span><Icon name="sliders-horizontal" /><strong>Filters</strong>{activeFilterCount > 0 && <span className="filter-bar__active-count">{activeFilterCount} applied</span>}</span><Icon name="chevron-down" className="filter-bar__chevron" size={17} /></summary>
            <div className="filter-bar__fields">
              <label>Event category<select value={filters.category} onChange={(event) => setFilters({ ...filters, category: event.target.value })}><option value="">All categories</option>{categories.map((category) => <option value={category} key={category}>{category}</option>)}</select></label>
              <label>Event type<select value={filters.eventType} onChange={(event) => setFilters({ ...filters, eventType: event.target.value })}><option value="">All event types</option>{eventTypes.map((eventType) => <option value={eventType} key={eventType}>{eventLabel(eventType)}</option>)}</select></label>
              <label>Actor<input type="search" value={filters.actor} placeholder="Name, email, or role" onChange={(event) => setFilters({ ...filters, actor: event.target.value })} /></label>
              <label>Organization<select value={filters.organization} onChange={(event) => setFilters({ ...filters, organization: event.target.value })}><option value="">All organizations</option>{[...organizationOptions.entries()].map(([id, name]) => <option value={id} key={id}>{name}</option>)}</select></label>
              <label>Outcome<select value={filters.outcome} onChange={(event) => setFilters({ ...filters, outcome: event.target.value })}><option value="">All outcomes</option>{outcomes.map((outcome) => <option value={outcome} key={outcome}>{eventLabel(outcome)}</option>)}</select></label>
              <label>From<input type="date" value={filters.from} onChange={(event) => setFilters({ ...filters, from: event.target.value })} /></label>
              <label>To<input type="date" value={filters.to} onChange={(event) => setFilters({ ...filters, to: event.target.value })} /></label>
              <button type="button" className="button button--secondary button--compact filter-bar__clear" disabled={!activeFilterCount} onClick={() => setFilters({ category: '', eventType: '', actor: '', outcome: '', organization: '', from: '', to: '' })}>Clear</button>
            </div>
          </details>
          <div className="records-toolbar">
            <p className="record-count" role="status" aria-live="polite">Showing {visible.length} of {filtered.length} matching audit {filtered.length === 1 ? 'record' : 'records'}{filtered.length !== events.length ? ` · ${events.length} total` : ''}</p>
            <label>Results shown<select value={limit} onChange={(event) => setLimit(Number(event.target.value))}>{RESULT_LIMITS.map((value) => <option value={value} key={value}>{value}</option>)}</select></label>
          </div>
          {filtered.length === 0 ? <EmptyState compact title="No matching audit events" description="Clear or adjust the filters to see other records." icon="search" /> : <div className="table-scroll" role="region" aria-label="Audit records" tabIndex="0"><table className="data-table data-table--audit"><caption className="sr-only">Audit records, newest first</caption><thead><tr><th scope="col">Event</th><th scope="col">Actor</th><th scope="col">Organization</th><th scope="col">Outcome</th><th scope="col">Timestamp</th><th scope="col">Correlation ID</th><th scope="col">Details</th></tr></thead><tbody>{visible.map((event, index) => {
            const key = event.id || event.sequence || index;
            const outcome = typeof event.outcome === 'string' ? event.outcome : event.outcome?.code || 'RECORDED';
            const organizationId = organizationIdOf(event);
            const organization = event.actor?.organizationName || event.organizationName || organizationNames.get(String(organizationId)) || 'Not applicable';
            return <tr key={key}><th scope="row" data-label="Event"><strong>{eventLabel(event.eventType || event.type || event.action)}</strong><small><span>{eventCategory(event)}</span><span>{actionLabel(event)}</span></small></th><td data-label="Actor"><strong>{actorLabel(event)}</strong><small>{event.actorRole || event.actor?.role || 'Role not recorded'}</small></td><td data-label="Organization">{organization}</td><td data-label="Outcome"><StatusPill status={outcome} /></td><td data-label="Timestamp">{formatDate(event.recordedAt || event.timestamp || event.createdAt)}</td><td data-label="Correlation ID"><code>{event.correlationId || 'Not recorded'}</code></td><td className="data-table__actions"><button className="button button--secondary button--compact" type="button" onClick={() => setSelectedId(String(key))}>Details <Icon name="chevron-right" size={16} /></button></td></tr>;
          })}</tbody></table></div>}
        </>}
      </section>

      <DetailDrawer open={Boolean(selected)} title={selected ? eventLabel(selected.eventType || selected.type || selected.action) : 'Audit event'} eyebrow="Audit record" onClose={() => setSelectedId(null)}>
        {selected && <div className="detail-content"><div className="detail-status-row"><StatusPill status={typeof selected.outcome === 'string' ? selected.outcome : selected.outcome?.code || 'RECORDED'} /><span className="read-only-label"><Icon name="clipboard-check" />Read-only evidence</span></div>{selectedDenialReason && <section className="authorization-decision authorization-decision--denied" aria-labelledby="authorization-decision-title"><span><Icon name="x-circle" size={22} /></span><div><p className="eyebrow">Authorization decision</p><h3 id="authorization-decision-title">{selectedDenialReason.title}</h3><p>Recorded technical reason: <code>{selectedDenialReason.code}</code></p></div></section>}<dl className="detail-list"><div><dt>Event category</dt><dd>{eventCategory(selected)}</dd></div><div><dt>Action</dt><dd>{actionLabel(selected)}</dd></div><div><dt>Timestamp</dt><dd>{formatDate(selected.recordedAt || selected.timestamp || selected.createdAt)}</dd></div><div><dt>Actor</dt><dd>{actorLabel(selected)}<span>{selected.actorRole || selected.actor?.role || 'Role not recorded'}</span></dd></div><div><dt>Organization</dt><dd>{selected.actor?.organizationName || selected.organizationName || organizationNames.get(String(organizationIdOf(selected))) || 'Not applicable'}</dd></div><div><dt>Purpose of use</dt><dd>{selectedPurpose ? <><strong>{selectedPurpose.label}</strong><small>HL7 v3 ActReason: {selectedPurpose.code}</small></> : 'Not recorded'}</dd></div><div><dt>Outcome</dt><dd>{eventLabel(typeof selected.outcome === 'string' ? selected.outcome : selected.outcome?.code || 'RECORDED')}</dd></div><div><dt>Correlation ID</dt><dd><code>{selected.correlationId || 'Not recorded'}</code></dd></div><div><dt>Consent reference</dt><dd><code>{selectedConsentReference}</code></dd></div><div><dt>Application target identifier</dt><dd><code>{selected.targetId || selected.transferId || 'Not recorded'}</code></dd></div></dl><section className="detail-section hash-evidence" aria-labelledby="hash-evidence-title"><h3 id="hash-evidence-title">Audit-chain hash evidence</h3><dl className="detail-list detail-list--single"><div><dt>Previous hash</dt><dd><code>{previousHash}</code></dd></div><div><dt>Current hash</dt><dd><code>{currentHash}</code></dd></div></dl></section><section className="detail-section"><h3>Recorded detail</h3><p>{selected.detail || selected.description || 'This event was recorded in the synthetic exchange audit chain.'}</p></section>{auditResource(selected) && <FhirJsonViewer bundle={auditResource(selected)} title="FHIR R4 AuditEvent" />}</div>}
      </DetailDrawer>
    </div>
  );
}
