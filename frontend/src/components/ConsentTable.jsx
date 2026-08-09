import { useMemo, useState } from 'react';
import { PURPOSES_OF_USE } from '../constants';
import { dateWithin, formatDateOnly, organizationId, organizationName, purposeMetadata, purposeOf, statusLabel } from '../utils';
import { EmptyState } from './EmptyState';
import { Icon } from './Icon';
import { EMPTY_FILTERS, RecordFilters } from './RecordFilters';
import { StatusPill } from './StatusPill';

const RESULT_LIMITS = [8, 16, 32];
const PENDING_STATES = ['PENDING', 'REQUESTED', 'CONSENT_PENDING'];

export function ConsentTable({ consents, organizations = [], onSelect }) {
  const [filters, setFilters] = useState({ ...EMPTY_FILTERS });
  const [limit, setLimit] = useState(RESULT_LIMITS[0]);
  const statuses = useMemo(() => [...new Set(consents.map((item) => item.status).filter(Boolean))].map((value) => ({ value, label: statusLabel(value) })), [consents]);
  const organizationOptions = useMemo(() => {
    const map = new Map();
    consents.forEach((consent) => {
      ['sender', 'recipient'].forEach((direction) => {
        const id = organizationId(consent, direction);
        if (id) map.set(String(id), organizationName(consent, direction, organizations));
      });
    });
    return [...map.entries()].map(([value, label]) => ({ value, label }));
  }, [consents, organizations]);
  const filtered = useMemo(() => consents.filter((consent) => (
    (!filters.status || consent.status === filters.status)
    && (!filters.purpose || purposeOf(consent) === filters.purpose)
    && (!filters.organization
      || String(organizationId(consent, 'sender')) === filters.organization
      || String(organizationId(consent, 'recipient')) === filters.organization)
    && dateWithin(consent.createdAt || consent.effectiveAt, filters.from, filters.to)
  )).sort((left, right) => new Date(right.updatedAt || right.createdAt || right.effectiveAt || 0) - new Date(left.updatedAt || left.createdAt || left.effectiveAt || 0)), [consents, filters]);
  const visible = filtered.slice(0, limit);
  const pendingCount = consents.filter((consent) => PENDING_STATES.includes(consent.status)).length;

  if (consents.length === 0) return <EmptyState title="No consent requests" description="New requests for this synthetic patient will appear here." icon="file-check-2" />;

  return (
    <div className="records-region">
      <div className="consent-queue-summary" role="status" aria-live="polite">
        <span><strong>{pendingCount}</strong> {pendingCount === 1 ? 'request needs' : 'requests need'} a decision</span>
        <span>{consents.length - pendingCount} previous {consents.length - pendingCount === 1 ? 'decision' : 'decisions'}</span>
      </div>
      <RecordFilters filters={filters} onChange={setFilters} statuses={statuses} purposes={PURPOSES_OF_USE} organizations={organizationOptions} label="Filter consent records" />
      {filtered.length === 0 ? <EmptyState compact title="No matching consents" description="Clear or adjust the filters to see other decisions." icon="search" /> : (
        <>
          <div className="records-toolbar">
            <p className="record-count" role="status" aria-live="polite">Showing {visible.length} of {filtered.length} matching consent {filtered.length === 1 ? 'request' : 'requests'}{filtered.length !== consents.length ? ` · ${consents.length} total` : ''}</p>
            <label>Results shown<select value={limit} onChange={(event) => setLimit(Number(event.target.value))}>{RESULT_LIMITS.map((value) => <option value={value} key={value}>{value}</option>)}</select></label>
          </div>
          <div className="table-scroll" role="region" aria-label="Consent decisions" tabIndex="0">
          <table className="data-table data-table--consents">
            <caption className="sr-only">Consent decisions</caption>
            <thead><tr><th scope="col">Requester</th><th scope="col">Recipient</th><th scope="col">Purpose</th><th scope="col">Expires</th><th scope="col">Status</th><th scope="col">Actions</th></tr></thead>
            <tbody>{visible.map((consent) => {
              const purpose = purposeMetadata(purposeOf(consent));
              return (
                <tr key={consent.id}>
                  <th scope="row" data-label="Requester">
                    <strong>{organizationName(consent, 'sender', organizations)}</strong>
                    <small className="sr-only">Requesting organization</small>
                  </th>
                  <td data-label="Recipient">{organizationName(consent, 'recipient', organizations)}</td>
                  <td data-label="Purpose"><strong>{purpose.label} <span className="table-cell__code">· HL7 {purpose.code}</span></strong></td>
                  <td data-label="Expires"><time dateTime={consent.expiresAt}>{formatDateOnly(consent.expiresAt)}</time></td>
                  <td data-label="Status"><StatusPill status={consent.status === 'PENDING' ? 'CONSENT_PENDING' : consent.status} /></td>
                  <td className="data-table__actions data-table__actions--single"><button type="button" className="button button--secondary button--compact" onClick={() => onSelect(consent)}>Review <Icon name="chevron-right" size={16} /></button></td>
                </tr>
              );
            })}</tbody>
          </table>
          </div>
        </>
      )}
    </div>
  );
}
