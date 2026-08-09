import { useState } from 'react';
import { Icon } from './Icon';

export const EMPTY_FILTERS = Object.freeze({
  query: '',
  status: '',
  consentStatus: '',
  purpose: '',
  organization: '',
  from: '',
  to: '',
  sort: 'date-desc',
});

export function RecordFilters({
  filters,
  onChange,
  statuses = [],
  consentStatuses = [],
  purposes = [],
  organizations = [],
  sortOptions = [],
  searchable = false,
  label = 'Filter records',
}) {
  const [expanded, setExpanded] = useState(() => (
    typeof window === 'undefined' || !window.matchMedia?.('(max-width: 700px)').matches
  ));
  const update = (key, value) => onChange({ ...filters, [key]: value });
  const active = Object.entries(filters).some(([key, value]) => key !== 'sort' && Boolean(value));
  const activeCount = Object.entries(filters).filter(([key, value]) => key !== 'sort' && Boolean(value)).length;
  const clear = () => onChange({ ...EMPTY_FILTERS, sort: filters.sort || 'date-desc' });

  return (
    <details className="filter-bar" aria-label={label} open={expanded} onToggle={(event) => setExpanded(event.currentTarget.open)}>
      <summary className="filter-bar__summary">
        <span><Icon name="sliders-horizontal" /><strong>Filters</strong>{activeCount > 0 && <span className="filter-bar__active-count">{activeCount} applied</span>}</span>
        <Icon name="chevron-down" className="filter-bar__chevron" size={17} />
      </summary>
      <div className="filter-bar__fields">
        {searchable && <label className="filter-bar__search filter-bar__control filter-bar__control--primary">Search<input type="search" value={filters.query || ''} placeholder="Patient, organization, purpose, or scope" onChange={(event) => update('query', event.target.value)} /></label>}
        <label className="filter-bar__control filter-bar__control--primary">{consentStatuses.length ? 'Transfer status' : 'Status'}<select value={filters.status} onChange={(event) => update('status', event.target.value)}><option value="">All statuses</option>{statuses.map((status) => <option key={status.value || status} value={status.value || status}>{status.label || status}</option>)}</select></label>
        {consentStatuses.length > 0 && <label className="filter-bar__control filter-bar__control--primary">Consent status<select value={filters.consentStatus || ''} onChange={(event) => update('consentStatus', event.target.value)}><option value="">All consent states</option>{consentStatuses.map((status) => <option key={status.value || status} value={status.value || status}>{status.label || status}</option>)}</select></label>}
        <label className="filter-bar__control filter-bar__control--primary">Purpose<select value={filters.purpose} onChange={(event) => update('purpose', event.target.value)}><option value="">All purposes</option>{purposes.map((purpose) => <option key={purpose.value} value={purpose.value}>{purpose.label}</option>)}</select></label>
        <label className="filter-bar__control filter-bar__control--secondary">Organization<select value={filters.organization} onChange={(event) => update('organization', event.target.value)}><option value="">All organizations</option>{organizations.map((organization) => <option key={organization.value} value={organization.value}>{organization.label}</option>)}</select></label>
        <label className="filter-bar__control filter-bar__control--secondary">From<input type="date" value={filters.from} onChange={(event) => update('from', event.target.value)} /></label>
        <label className="filter-bar__control filter-bar__control--secondary">To<input type="date" value={filters.to} onChange={(event) => update('to', event.target.value)} /></label>
        {sortOptions.length > 0 && <label className="filter-bar__control filter-bar__control--secondary">Sort<select value={filters.sort || 'date-desc'} onChange={(event) => update('sort', event.target.value)}>{sortOptions.map((option) => <option value={option.value} key={option.value}>{option.label}</option>)}</select></label>}
        <button type="button" className="button button--secondary button--compact filter-bar__clear" disabled={!active} onClick={clear}>Clear</button>
      </div>
    </details>
  );
}
