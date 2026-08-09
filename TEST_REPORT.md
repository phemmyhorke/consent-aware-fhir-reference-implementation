# Test and Validation Report

Release: **1.0.0**  
Scope: backend, frontend, PostgreSQL migrations, synthetic workflow verification, validation screenshots, and release packaging

The results below are the recorded results supplied with this validated source snapshot. The public-packaging cleanup changed names and documentation around the validation pipeline but did not intentionally alter application business logic. A full rerun is recommended after environmental or code changes.

## Summary

| Gate | Recorded result |
| --- | --- |
| Backend clean suite on Java 21 | **58 passed; 0 failures, 0 errors, 0 skipped** |
| Backend executable package | Passed |
| Frontend `npm ci` | Passed |
| Frontend lint | Passed |
| Frontend Vitest | **57 passed in 24 files** |
| Frontend production build | Passed |
| PostgreSQL / Flyway runtime | PostgreSQL 16.14; Flyway V1–V4; schema version 4 |
| Live workflow verifier | **4 role logins, 5 purpose transfers, 128 assertions passed** |
| Validation screenshot capture | **1 Playwright scenario; 19 PNGs generated and manifest-validated** |
| Automated axe records | **11 scans; zero critical/serious blocking violations and zero total recorded violations** |
| Source release packaging | Passed |

## Runtime baselines

- Java 21 for backend build and runtime
- Node.js 22 LTS with npm 10+ for frontend build and test
- PostgreSQL 16
- HAPI FHIR R4; no US Core conformance claim

## Backend coverage

Recorded integration coverage includes:

- authentication and database-backed principal context;
- role and organization authorization;
- consent approval, denial, expiration, revocation, purpose, actions, resource scope, and date checks;
- FHIR R4 generation, parsing, validation, and structured issues;
- Consent, DocumentReference, Provenance, Practitioner, PractitionerRole, Organization, and AuditEvent semantics;
- protected package creation and access checks;
- digest, signature, and integrity rejection;
- audit correlation and application audit-chain verification; and
- readiness numerators, denominators, and resource-type counts.

Run:

```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./mvnw clean test
./mvnw -DskipTests package
```

## Frontend coverage

Recorded coverage includes facility, patient, recipient, and auditor modes; consent review and actions; request scope; validation and delivery; package access; audit filters and details; readiness denominators; error handling; responsive behavior; and focus-aware components.

Run:

```bash
cd frontend
npm ci
npm run lint
npm run test:run
npm run build
```

## Live synthetic workflow

With PostgreSQL, backend, and frontend running:

```bash
./scripts/verify-live-workflows.sh
```

The recorded run passed four role logins, five purpose transfers, and 128 assertions. Successful exchange reached approved, verified, valid, and accessed states. Denied, expired, revoked, wrong-organization, unauthenticated, invalid-FHIR, and auditor-mutation cases were blocked.

## Validation screenshot pipeline

```bash
./scripts/capture-validation-evidence.sh --list
VALIDATION_CAPTURE_CONFIRMED=1 ./scripts/capture-validation-evidence.sh
./scripts/capture-validation-evidence.sh --verify
```

The packaged set contains exactly 19 lossless PNG files under `artifacts/validation-evidence/hd/`. `SCREENSHOT_MANIFEST.json` records filename, dimensions, byte size, SHA-256, role, workflow state, and capture settings. `axe-results.json` records 11 representative scans.

## Accessibility boundary

Automated axe checks detect only rules exercised in the captured DOM states. They cannot establish complete WCAG 2.2 AA conformance and do not replace manual keyboard, screen-reader, high-contrast, zoom/reflow, cognitive, and healthcare-user testing.

## Security and clinical boundaries

- Synthetic data only.
- HAPI FHIR R4 validation is not US Core certification.
- The prototype is not approved for clinical or regulated deployment.
- Cryptographic controls have not been independently certified for production use.
- The application audit chain is tamper-evident rather than immutable external logging.
