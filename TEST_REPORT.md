# Test and Validation Report

- Release: **1.0.0**
- Validated source commit: **`71f2d9afc083ea5c0d9dad98179ed4cf8e06369f`**
- Execution date: **August 9, 2026**
- Execution context: **Local Mac, outside the Codex sandbox**
- Scope: backend, frontend, PostgreSQL migrations, synthetic workflow verification, validation screenshots, and release packaging

The complete v1.0.0 validation was reproduced successfully on August 9, 2026, against the exact source commit above. The curated evidence records this reproducible source state; validation should be rerun after environmental or code changes.

## Summary

| Gate | Reproduced result |
| --- | --- |
| Backend clean suite on Java 21 | **58 passed; 0 failures, 0 errors, 0 skipped** |
| Backend executable package | **BUILD SUCCESS; executable Spring Boot JAR produced** |
| Frontend `npm ci` | Success |
| Frontend lint | Success |
| Frontend Vitest | **57 passed in 24 files** |
| Frontend production build | Success |
| Live workflow verifier | **PASS; 4 role logins, 5 fresh purpose transfers, 128 assertions** |
| Validation screenshot capture | **1 Playwright scenario passed; 19 lossless PNGs regenerated and verified** |
| Automated axe records | **11 fresh scans; zero critical/serious blocking violations and zero total recorded violations** |

## Reproduced environment

- Java 21.0.12 LTS
- Maven 3.9.9
- Node.js 22.23.2
- npm 10.9.8
- Docker, Docker Compose, and jq available
- PostgreSQL 16 is the configured release runtime.
- HAPI FHIR R4 validation is not US Core certification.

## Backend coverage

The reproduced backend suite includes integration coverage for:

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

The reproduced frontend suite covers facility, patient, recipient, and auditor modes; consent review and actions; request scope; validation and delivery; package access; audit filters and details; readiness denominators; error handling; responsive behavior; and focus-aware components.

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

The reproduced live verifier returned PASS with four role logins, five fresh purpose transfers, and 128 assertions. It verified successful exchange; denied, expired, and revoked consent; wrong-organization blocking; invalid-FHIR behavior; and read-only auditor behavior. Modified-package rejection was not intentionally exercised by altering the live database; the existing backend integration tests cover that rejection path.

## Validation screenshot pipeline

```bash
./scripts/capture-validation-evidence.sh --list
VALIDATION_CAPTURE_CONFIRMED=1 ./scripts/capture-validation-evidence.sh
./scripts/capture-validation-evidence.sh --verify
```

The fresh Playwright run passed one scenario and regenerated exactly 19 lossless PNG files under `artifacts/validation-evidence/hd/`. Verification confirmed every filename, dimension, byte size, and SHA-256 value. `SCREENSHOT_MANIFEST.json` identifies source commit `71f2d9afc083ea5c0d9dad98179ed4cf8e06369f` and generation timestamp `2026-08-09T19:56:39.338Z`. Fresh `axe-results.json` evidence contains 11 scans with no recorded violations, including no critical/serious blocking violations. The curated execution record is in `artifacts/validation-evidence/execution/README.md`; mutable raw Playwright reporter and runner output is excluded from the public release.

## Accessibility boundary

Automated axe checks detect only rules exercised in the captured DOM states. They cannot establish complete WCAG 2.2 AA conformance and do not replace manual keyboard, screen-reader, high-contrast, zoom/reflow, cognitive, and healthcare-user testing.

## Security and clinical boundaries

- Synthetic data only; not for clinical use.
- HAPI FHIR R4 validation is not US Core certification.
- No production deployment or organizational adoption is claimed.
- The prototype is not clinically validated or approved for regulated deployment.
- Prototype cryptographic controls have not been independently certified for production use.
- The application audit chain is tamper-evident rather than immutable external logging.
