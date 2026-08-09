export const PRODUCT_NAME = 'Consent-Aware FHIR Exchange Prototype';
export const PRODUCT_SHORT_NAME = 'Consent-Aware';
export const PRODUCT_DESCRIPTOR = 'FHIR Exchange Prototype';
export const PROTOTYPE_LABEL = 'Synthetic Prototype';
export const PROTOTYPE_VERSION = 'Version 1.0';
export const PROTOTYPE_DATE = 'July 2026';
export const SYNTHETIC_BANNER = 'Synthetic Prototype — No Real Patient Data';

export const ROLE_PRESENTATION = Object.freeze({
  FACILITY_USER: Object.freeze({
    label: 'Facility user',
    workspaceLabel: 'Facility operations',
    description: 'Request, validate, deliver, and receive authorized synthetic exchanges.',
    icon: 'hospital',
  }),
  PATIENT: Object.freeze({
    label: 'Patient',
    workspaceLabel: 'Patient consent',
    description: 'Review who is requesting information, why it is needed, and what permission allows.',
    icon: 'user-round',
  }),
  SYSTEM_AUDITOR: Object.freeze({
    label: 'System auditor',
    workspaceLabel: 'Read-only assurance',
    description: 'Inspect exchange evidence, authorization outcomes, and audit-chain integrity.',
    icon: 'clipboard-check',
  }),
});

export const DEMO_ACCOUNTS = [
  {
    email: 'facility.a@synthetic.example',
    password: 'demo-password',
    label: 'Facility A clinician',
    description: 'Request and deliver records',
    role: 'FACILITY_USER',
    icon: 'hospital',
  },
  {
    email: 'patient@synthetic.example',
    password: 'demo-password',
    label: 'Synthetic patient',
    description: 'Review consent decisions',
    role: 'PATIENT',
    icon: 'user-round',
  },
  {
    email: 'facility.b@synthetic.example',
    password: 'demo-password',
    label: 'Facility B clinician',
    description: 'Access received packages',
    role: 'FACILITY_USER',
    icon: 'building-2',
  },
  {
    email: 'auditor@synthetic.example',
    password: 'demo-password',
    label: 'System auditor',
    description: 'Review read-only exchange evidence',
    role: 'SYSTEM_AUDITOR',
    icon: 'clipboard-check',
  },
];

export const PURPOSE_CATALOG = Object.freeze({
  TREATMENT: Object.freeze({
    value: 'TREATMENT',
    code: 'TREAT',
    label: 'Treatment',
    description: 'Use the selected information to provide care to the patient.',
  }),
  CARE_COORDINATION: Object.freeze({
    value: 'CARE_COORDINATION',
    code: 'COC',
    label: 'Care coordination',
    description: 'Coordinate services and transitions among members of the care team.',
  }),
  PATIENT_REQUEST: Object.freeze({
    value: 'PATIENT_REQUEST',
    code: 'PATRQT',
    label: 'Patient-directed request',
    description: 'Exchange information at the patient’s direction for their requested use.',
  }),
  PAYMENT: Object.freeze({
    value: 'PAYMENT',
    code: 'HPAYMT',
    label: 'Payment',
    description: 'Support a healthcare payment, claim, or benefits activity.',
  }),
  HEALTHCARE_OPERATIONS: Object.freeze({
    value: 'HEALTHCARE_OPERATIONS',
    code: 'HOPERAT',
    label: 'Healthcare operations',
    description: 'Support an authorized operational activity such as quality improvement.',
  }),
});

export const PURPOSES_OF_USE = Object.values(PURPOSE_CATALOG);

export const FHIR_RESOURCE_CATALOG = Object.freeze([
  {
    type: 'Patient',
    label: 'Patient demographics',
    description: 'Identifiers and core demographic information for the synthetic patient.',
    availability: 'active',
  },
  {
    type: 'Encounter',
    label: 'Encounters',
    description: 'Synthetic visits, care settings, participants, and encounter timing.',
    availability: 'active',
  },
  {
    type: 'Observation',
    label: 'Observations',
    description: 'Synthetic clinical measurements and coded results.',
    availability: 'active',
  },
  {
    type: 'Condition',
    label: 'Conditions',
    description: 'Synthetic problem-list and diagnosis information.',
    availability: 'active',
  },
  {
    type: 'AllergyIntolerance',
    label: 'Allergies and intolerances',
    description: 'Allergy or intolerance assertions and recorded reactions.',
    availability: 'planned',
  },
  {
    type: 'MedicationRequest',
    label: 'Medication requests',
    description: 'Medication orders, intent, dosage, and prescribing context.',
    availability: 'planned',
  },
  {
    type: 'DiagnosticReport',
    label: 'Diagnostic reports',
    description: 'Laboratory, pathology, and imaging report summaries.',
    availability: 'planned',
  },
  {
    type: 'DocumentReference',
    label: 'Clinical documents',
    description: 'Metadata and references for clinical documents.',
    availability: 'planned',
  },
]);

export const FHIR_RESOURCE_TYPES = FHIR_RESOURCE_CATALOG
  .filter((resource) => resource.availability === 'active')
  .map((resource) => resource.type);

export const FHIR_RESOURCE_REFERENCE = Object.freeze([
  {
    type: 'DocumentReference',
    label: 'Consent decision source',
    description: 'System-generated FHIR record representing the patient-facing consent decision and verification evidence.',
    availability: 'system',
  },
  ...FHIR_RESOURCE_CATALOG,
  {
    type: 'Consent',
    label: 'Consent evidence',
    description: 'System-generated evidence of the patient decision, scope, purpose, actions, and effective period.',
    availability: 'system',
  },
  {
    type: 'Provenance',
    label: 'Exchange provenance',
    description: 'System-generated lineage showing who assembled the package and on whose behalf.',
    availability: 'system',
  },
  {
    type: 'Practitioner',
    label: 'Provider identity',
    description: 'Synthetic identity for a provider participating in the exchange.',
    availability: 'system',
  },
  {
    type: 'PractitionerRole',
    label: 'Provider role',
    description: 'Synthetic provider role linking the practitioner to the participating organization.',
    availability: 'system',
  },
  {
    type: 'AuditEvent',
    label: 'Audit event',
    description: 'System-recorded evidence of an exchange, authorization decision, or access attempt.',
    availability: 'system',
  },
  {
    type: 'Bundle',
    label: 'Exchange package',
    description: 'The FHIR R4 container that carries the scoped synthetic resources together.',
    availability: 'container',
  },
  {
    type: 'Organization',
    label: 'Organization',
    description: 'The healthcare organization associated with a patient, provider, or exchange action.',
    availability: 'system',
  },
]);

export const NAVIGATION_ITEMS = Object.freeze([
  { id: 'overview', label: 'Overview', icon: 'layout-dashboard', roles: ['FACILITY_USER', 'PATIENT', 'SYSTEM_AUDITOR'] },
  { id: 'transfers', label: 'Transfer requests', icon: 'send', roles: ['FACILITY_USER'] },
  { id: 'consents', label: 'Consent decisions', icon: 'file-check-2', roles: ['PATIENT'] },
  { id: 'received', label: 'Received packages', icon: 'inbox', roles: ['FACILITY_USER'] },
  { id: 'audit', label: 'Audit records', icon: 'scroll-text', roles: ['FACILITY_USER', 'PATIENT', 'SYSTEM_AUDITOR'] },
  { id: 'validation', label: 'FHIR validation', icon: 'badge-check', roles: ['FACILITY_USER'] },
  { id: 'readiness', label: 'System readiness', icon: 'activity', roles: ['FACILITY_USER', 'PATIENT', 'SYSTEM_AUDITOR'] },
]);

export const LIFECYCLE_STEPS = [
  'REQUESTED',
  'CONSENT_PENDING',
  'APPROVED',
  'FHIR_VALIDATED',
  'ENCRYPTED',
  'DELIVERED',
  'ACCESSED',
];

export const TERMINAL_STATUSES = ['DENIED', 'EXPIRED', 'REVOKED'];

export const STATUS_LABELS = {
  REQUESTED: 'Requested',
  PENDING: 'Consent pending',
  CONSENT_PENDING: 'Consent pending',
  APPROVED: 'Approved',
  DENIED: 'Denied',
  FHIR_VALIDATED: 'FHIR validated',
  ENCRYPTED: 'Encrypted',
  DELIVERED: 'Delivered',
  ACCESSED: 'Accessed',
  EXPIRED: 'Expired',
  REVOKED: 'Revoked',
};

export const DEFAULT_SECTION_BY_ROLE = {
  FACILITY_USER: 'overview',
  PATIENT: 'consents',
  SYSTEM_AUDITOR: 'audit',
};
