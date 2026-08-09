import { FHIR_RESOURCE_REFERENCE, PURPOSE_CATALOG, STATUS_LABELS } from './constants';

export function asArray(value) {
  if (Array.isArray(value)) return value;
  if (Array.isArray(value?.content)) return value.content;
  if (Array.isArray(value?.items)) return value.items;
  if (Array.isArray(value?.data)) return value.data;
  return [];
}

export function formatDate(value, fallback = 'Not recorded') {
  if (!value) return fallback;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-US', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(date);
}

export function formatDateOnly(value, fallback = 'Not recorded') {
  if (!value) return fallback;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-US', { dateStyle: 'medium' }).format(date);
}

export function statusLabel(status) {
  return STATUS_LABELS[status] || String(status || 'Unknown')
    .replaceAll('_', ' ')
    .toLowerCase()
    .replace(/^./, (character) => character.toUpperCase());
}

export function getExperience(user) {
  if (user?.role === 'PATIENT') return 'PATIENT';
  if (user?.role === 'SYSTEM_AUDITOR') return 'AUDITOR';
  if (user?.role === 'FACILITY_USER') return 'FACILITY';
  return 'UNKNOWN';
}

export function roleLabel(role) {
  if (role === 'FACILITY_USER') return 'Facility user';
  if (role === 'PATIENT') return 'Patient';
  if (role === 'SYSTEM_AUDITOR') return 'System auditor';
  return 'Unrecognized role';
}

export function displayName(entity, fallback = 'Unknown') {
  return entity?.displayName || entity?.name || entity?.fullName || entity?.email || fallback;
}

export function resourceTypesOf(entity) {
  const value = entity?.resourceTypes || entity?.permittedResourceTypes || entity?.requestedResourceTypes || [];
  if (Array.isArray(value)) return value;
  if (typeof value === 'string') return value.split(',').map((item) => item.trim()).filter(Boolean);
  return [];
}

export function resourceMetadata(type) {
  const plainLabel = String(type || 'FHIR resource').replace(/([a-z0-9])([A-Z])/g, '$1 $2');
  return FHIR_RESOURCE_REFERENCE.find((resource) => resource.type === type) || {
    type,
    label: plainLabel,
    description: `${plainLabel} information included in the approved FHIR R4 exchange scope.`,
    availability: 'active',
  };
}

export function splitResourceTypes(entity) {
  return resourceTypesOf(entity).reduce((result, type) => {
    const availability = resourceMetadata(type).availability;
    if (availability === 'system' || availability === 'container') result.evidence.push(type);
    else result.clinical.push(type);
    return result;
  }, { clinical: [], evidence: [] });
}

export function purposeMetadata(value) {
  const normalized = value?.value || value?.name || value || 'TREATMENT';
  return PURPOSE_CATALOG[normalized] || {
    value: normalized,
    code: '—',
    label: statusLabel(normalized),
    description: 'Purpose supplied by the exchange service.',
  };
}

export function purposeOf(entity) {
  return entity?.purposeOfUse || entity?.purpose || 'TREATMENT';
}

export function transferIdOf(consent) {
  return consent?.transferId || consent?.transfer?.id;
}

export function bundleFrom(payload) {
  return payload?.bundle || payload?.fhirBundle || payload?.data?.bundle || payload?.data?.fhirBundle || null;
}

export function organizationName(entity, direction = 'sender', organizations = []) {
  const directory = Array.isArray(organizations) ? organizations : [];
  if (direction === 'recipient') {
    const embedded = entity?.recipientOrganizationName || displayName(entity?.recipientOrganization, '');
    const id = organizationId(entity, direction);
    const fromDirectory = directory.find((organization) => String(organization.id) === String(id));
    return embedded || displayName(fromDirectory, 'Receiving organization');
  }
  const embedded = entity?.senderOrganizationName
    || entity?.requesterOrganizationName
    || entity?.requestingOrganizationName
    || displayName(entity?.senderOrganization || entity?.requesterOrganization, '');
  const id = organizationId(entity, direction);
  const fromDirectory = directory.find((organization) => String(organization.id) === String(id));
  return embedded || displayName(fromDirectory, 'Requesting organization');
}

export function organizationId(entity, direction = 'sender') {
  if (direction === 'recipient') return entity?.recipientOrganizationId || entity?.recipientOrganization?.id;
  return entity?.senderOrganizationId
    || entity?.requesterOrganizationId
    || entity?.requestingOrganizationId
    || entity?.senderOrganization?.id
    || entity?.requesterOrganization?.id;
}

export function dateWithin(value, from, to) {
  if (!from && !to) return true;
  if (!value) return false;
  const time = new Date(value).getTime();
  if (Number.isNaN(time)) return false;
  const start = from ? new Date(`${from}T00:00:00`).getTime() : Number.NEGATIVE_INFINITY;
  const end = to ? new Date(`${to}T23:59:59.999`).getTime() : Number.POSITIVE_INFINITY;
  return time >= start && time <= end;
}

export function truncateIdentifier(value, visible = 8) {
  if (!value) return 'Not recorded';
  const text = String(value);
  if (text.length <= visible * 2 + 1) return text;
  return `${text.slice(0, visible)}…${text.slice(-visible)}`;
}
