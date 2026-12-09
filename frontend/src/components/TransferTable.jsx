import { useMemo, useState } from 'react';
import { PURPOSES_OF_USE } from '../constants';
import {
  dateWithin,
  displayName,
  formatDate,
  organizationId,
  organizationName,
  purposeMetadata,
  purposeOf,
  resourceMetadata,
  resourceTypesOf,
  splitResourceTypes,
  statusLabel,
} from '../utils';
import { EmptyState } from './EmptyState';
import { Icon } from './Icon';
import { EMPTY_FILTERS, RecordFilters } from './RecordFilters';
import { StatusPill } from './StatusPill';

const RESULT_LIMITS = [10, 25, 50];
const CONSENT_STATES = ['PENDING', 'APPROVED', 'DENIED', 'EXPIRED', 'REVOKED'];
const SORT_OPTIONS = [
  { value: 'date-desc', label: 'Newest first' },
  { value: 'date-asc', label: 'Oldest first' },
  { value: 'patient-asc', label: 'Patient A–Z' },
  { value: 'purpose-asc', label: 'Purpose A–Z' },
  { value: 'status-asc', label: 'Transfer status A–Z' },
];

function uniqueOrganizations(records) {
  const map = new Map();
  records.forEach((record) => {
    ['sender', 'recipient'].forEach((direction) => {
      const id = organizationId(record, direction);
      if (id) map.set(String(id), organizationName(record, direction));
    });
  });
  return [...map.entries()].map(([value, label]) => ({ value, label }));
}

function relevantDate(transfer, mode) {
  if (mode === 'received') return transfer.deliveredAt || transfer.updatedAt || transfer.createdAt;
  return transfer.createdAt || transfer.updatedAt;
}

function isDeliveredPackage(transfer) {
  return Boolean(
    transfer.deliveredAt
    || transfer.accessedAt
    || ['DELIVERED', 'ACCESSED'].includes(transfer.status),
  );
}

function receivedEvidence(transfer, evidence = {}) {
  const integrityState = evidence.packageIntegrity || transfer.packageIntegrity;
  const validationState = evidence.fhirValidationState || transfer.fhirValidationState;
  const accessState = evidence.accessStatus || transfer.accessStatus;
  return {
    integrity: integrityState === 'VERIFIED' ? 'Verified on access' : transfer.bundleHash ? 'Digest recorded' : 'Not available',
    validation: validationState === 'VALID' ? 'Valid on access' : isDeliveredPackage(transfer) ? 'Validated for delivery' : 'Not available',
    access: accessState === 'ACCESSED' || transfer.status === 'ACCESSED' || transfer.accessedAt ? 'Previously accessed' : 'Not yet opened',
  };
}

function compareTransfers(left, right, sort, mode) {
  if (sort === 'patient-asc') {
    return displayName(left.patient || { displayName: left.patientName }, '').localeCompare(
      displayName(right.patient || { displayName: right.patientName }, ''),
    );
  }
  if (sort === 'purpose-asc') return purposeMetadata(purposeOf(left)).label.localeCompare(purposeMetadata(purposeOf(right)).label);
  if (sort === 'status-asc') return statusLabel(left.status).localeCompare(statusLabel(right.status));
  const leftTime = new Date(relevantDate(left, mode) || 0).getTime();
  const rightTime = new Date(relevantDate(right, mode) || 0).getTime();
  return sort === 'date-asc' ? leftTime - rightTime : rightTime - leftTime;
}

export function TransferTable({ transfers, consents = [], evidenceByTransfer = {}, mode = 'all', user, onSelect, actionFor }) {
  const [filters, setFilters] = useState({ ...EMPTY_FILTERS });
  const [limit, setLimit] = useState(RESULT_LIMITS[0]);
  const scoped = useMemo(() => transfers.filter((transfer) => {
    if (mode === 'sent') return String(organizationId(transfer, 'sender')) === String(user?.organizationId);
    if (mode === 'received') {
      return String(organizationId(transfer, 'recipient')) === String(user?.organizationId)
        && isDeliveredPackage(transfer);
    }
    return true;
  }), [mode, transfers, user?.organizationId]);

  const consentByTransfer = useMemo(() => {
    const map = new Map();
    consents.forEach((consent) => {
      if (consent.transferId) map.set(String(consent.transferId), consent);
      if (consent.id) map.set(`consent:${consent.id}`, consent);
    });
    return map;
  }, [consents]);
  const consentFor = (transfer) => consentByTransfer.get(String(transfer.id))
    || consentByTransfer.get(`consent:${transfer.consentId}`)
    || null;
  const consentStatusFor = (transfer) => consentFor(transfer)?.status || transfer.consentStatus || '';

  const statuses = useMemo(
    () => [...new Set(scoped.map((item) => item.status).filter(Boolean))].map((value) => ({ value, label: statusLabel(value) })),
    [scoped],
  );
  const consentStatuses = useMemo(() => {
    const visible = new Set(scoped.map(consentStatusFor).filter(Boolean));
    return CONSENT_STATES.filter((value) => visible.has(value) || ['PENDING', 'APPROVED'].includes(value))
      .map((value) => ({ value, label: statusLabel(value) }));
  }, [scoped, consentByTransfer]); // eslint-disable-line react-hooks/exhaustive-deps
  const organizations = useMemo(() => uniqueOrganizations(scoped), [scoped]);

  const filtered = useMemo(() => {
    const query = (filters.query || '').trim().toLowerCase();
    return scoped.filter((transfer) => {
      const purpose = purposeOf(transfer);
      const consentStatus = consentStatusFor(transfer);
      const scope = resourceTypesOf(transfer);
      const searchable = [
        displayName(transfer.patient || { displayName: transfer.patientName }, 'Synthetic patient'),
        organizationName(transfer, 'sender'),
        organizationName(transfer, 'recipient'),
        purposeMetadata(purpose).label,
        purposeMetadata(purpose).code,
        transfer.status,
        consentStatus,
        ...scope,
      ].join(' ').toLowerCase();
      const organizationMatch = !filters.organization
        || String(organizationId(transfer, 'sender')) === filters.organization
        || String(organizationId(transfer, 'recipient')) === filters.organization;
      return (!query || searchable.includes(query))
        && (!filters.status || transfer.status === filters.status)
        && (!filters.consentStatus || consentStatus === filters.consentStatus)
        && (!filters.purpose || purpose === filters.purpose)
        && organizationMatch
        && dateWithin(relevantDate(transfer, mode), filters.from, filters.to);
    }).sort((left, right) => compareTransfers(left, right, filters.sort, mode));
  }, [filters, mode, scoped, consentByTransfer]); // eslint-disable-line react-hooks/exhaustive-deps
  const visible = filtered.slice(0, limit);

  if (scoped.length === 0) {
    return <EmptyState title={mode === 'received' ? 'No received packages' : 'No transfer requests'} description={mode === 'received' ? 'Packages delivered to this organization will appear here.' : 'Create a synthetic transfer request to begin the workflow.'} icon={mode === 'received' ? 'inbox' : 'send'} />;
  }

  return (
    <div className="records-region">
      <RecordFilters
        filters={filters}
        onChange={setFilters}
        statuses={statuses}
        consentStatuses={consentStatuses}
        purposes={PURPOSES_OF_USE}
        organizations={organizations}
        sortOptions={SORT_OPTIONS}
        searchable
        label="Search, filter, and sort transfer records"
      />
      <div className="records-toolbar">
        <p className="record-count" role="status" aria-live="polite">
          Showing {visible.length} of {filtered.length} matching {filtered.length === 1 ? 'transfer' : 'transfers'}
          {filtered.length !== scoped.length ? ` · ${scoped.length} total` : ''}
        </p>
        <label>Results shown<select value={limit} onChange={(event) => setLimit(Number(event.target.value))}>{RESULT_LIMITS.map((value) => <option value={value} key={value}>{value}</option>)}</select></label>
      </div>
      {filtered.length === 0 ? (
        <EmptyState compact title="No matching transfers" description="Clear or adjust the search and filters to see other records." icon="search" />
      ) : (
        <div className="table-scroll" role="region" aria-label="Transfer records" tabIndex="0">
          <table className={`data-table data-table--transfers data-table--${mode}`}>
            <caption className="sr-only">Transfer records</caption>
            <thead><tr>
              <th scope="col">Patient</th>
              {mode === 'all' && <th scope="col">Requester</th>}
              <th scope="col">{mode === 'received' ? 'Sender' : 'Recipient'}</th>
              <th scope="col">Purpose</th>
              {mode !== 'received' && <th scope="col">Resource scope</th>}
              <th scope="col">Consent</th>
              <th scope="col">Transfer</th>
              {mode === 'received' && <><th scope="col">Integrity</th><th scope="col">FHIR validation</th><th scope="col">Access history</th></>}
              <th scope="col">{mode === 'received' ? 'Delivered' : 'Created'}</th>
              <th scope="col">Actions</th>
            </tr></thead>
            <tbody>
              {visible.map((transfer) => {
                const patient = transfer.patient || { displayName: transfer.patientName };
                const purpose = purposeMetadata(purposeOf(transfer));
                const { clinical: clinicalScope, evidence: generatedScope } = splitResourceTypes(transfer);
                const consentStatus = consentStatusFor(transfer);
                const evidence = receivedEvidence(transfer, evidenceByTransfer[transfer.id]);
                const rowAction = actionFor?.(transfer);
                const systemEvidenceLabel = generatedScope.length
                  ? `System-generated exchange evidence: ${generatedScope.length} types`
                  : 'System-generated exchange evidence is added during validation';
                return (
                  <tr key={transfer.id}>
                    <th scope="row" data-label="Patient">
                      <strong>{displayName(patient, 'Synthetic patient')}</strong>
                      <small className="sr-only">Synthetic record</small>
                    </th>
                    {mode === 'all' && <td data-label="Requester">{organizationName(transfer, 'sender')}</td>}
                    <td data-label={mode === 'received' ? 'Sender' : 'Recipient'}>{organizationName(transfer, mode === 'received' ? 'sender' : 'recipient')}</td>
                    <td data-label="Purpose">
                      <strong>{purpose.label} <span className="table-cell__code">· HL7 {purpose.code}</span></strong>
                    </td>
                    {mode !== 'received' && <td data-label="Resource scope" className="table-cell--scope">
                      <strong className="table-cell__scope-summary">{clinicalScope.length} clinical {clinicalScope.length === 1 ? 'category' : 'categories'}</strong>
                      <small className="table-cell__scope-categories">{clinicalScope.length ? clinicalScope.map((type) => resourceMetadata(type).label).join(', ') : 'None selected'}</small>
                      <small className="sr-only" aria-label={systemEvidenceLabel}>{systemEvidenceLabel}</small>
                    </td>}
                    <td data-label="Consent">{consentStatus ? <StatusPill status={consentStatus === 'PENDING' ? 'CONSENT_PENDING' : consentStatus} /> : <span className="muted">Not available</span>}</td>
                    <td data-label="Transfer"><StatusPill status={transfer.status} /></td>
                    {mode === 'received' && <><td data-label="Integrity"><strong>{evidence.integrity}</strong></td><td data-label="FHIR validation"><strong>{evidence.validation}</strong></td><td data-label="Access history"><strong>{evidence.access}</strong></td></>}
                    <td data-label={mode === 'received' ? 'Delivered' : 'Created'}><time dateTime={relevantDate(transfer, mode)}>{formatDate(relevantDate(transfer, mode))}</time></td>
                    <td className={`data-table__actions data-table__actions--${rowAction ? 'multi' : 'single'}`}>
                      {rowAction}
                      <button type="button" className="button button--secondary button--compact" onClick={() => onSelect?.(transfer)}>
                        Details <Icon name="chevron-right" size={16} />
                      </button>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
