# Changelog

## 1.0.0 — August 2026

### Public distribution

- Prepared a clean public source package with neutral engineering terminology and version `1.0.0`.
- Added Apache License 2.0, project notice, authorship documentation, AI-assisted-development record, contribution guidance, and source inventory.
- Documented the 2024 Western Illinois University CS 599 academic foundation and its progression into the current synthetic reference implementation.
- Separated academic continuity, project provenance, project design, and AI-assisted-development records into single-source documents linked through `DOCUMENTATION_INDEX.md`.
- Preserved explicit public-repository, evidence, privacy, and versioning boundaries.

### Consent and FHIR R4

- Implemented bounded patient-directed consent with approval, denial, revocation, expiration, organization scope, actions, purpose, resource scope, consent dates, and clinical `dataPeriod`.
- Preserved exact purpose mappings for treatment, care coordination, patient request, payment, and healthcare operations.
- Generated FHIR R4 Bundle, Consent, DocumentReference, Provenance, Practitioner, PractitionerRole, Organization, and AuditEvent records where applicable.
- Retained HAPI FHIR R4 validation boundaries without claiming US Core conformance.

### Security and auditability

- Enforced authenticated role, patient, and organization context in the backend.
- Blocked denied, expired, revoked, wrong-organization, unauthenticated, invalid-FHIR, and auditor-mutation paths.
- Recorded protected-package, digest, signature, consent, purpose, correlation, and audit details.
- Retained the limitation that the application audit chain is tamper-evident rather than immutable external logging.

### Interface and accessibility

- Refined facility, patient, recipient, and auditor workspaces around task-specific navigation and operational tables.
- Preserved the visible synthetic-data warning and read-only auditor treatment.
- Added responsive layouts, keyboard/focus behavior, reduced-motion handling, and plain-language consent review.

### Validation pipeline

- Added `frontend/playwright.validation.config.ts` and `frontend/e2e/validation-evidence.e2e.ts`.
- Added `scripts/capture-validation-evidence.sh` and `scripts/validation-evidence-manifest.mjs`.
- Preserved 19 lossless validation screenshots with per-file SHA-256 values and 11 axe scan records.
- Added `scripts/create-release.sh` for allowlisted source packaging.
