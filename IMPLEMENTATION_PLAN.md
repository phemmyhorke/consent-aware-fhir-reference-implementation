# Consent-Aware FHIR Exchange Prototype Implementation Plan

Status: **implemented and packaged as public release 1.0.0**  
Scope: executable local demonstration using synthetic data only

## Authority and responsibility

- `backend/` is the executable backend.
- `frontend/` is the executable frontend.
- PostgreSQL and `backend/src/main/resources/db/migration/` are the persistence authority.
- Femi Oke is the project designer and project maintainer.
- AI-assisted software engineering tools were used under Femi Oke's direction; see `AI_ASSISTED_DEVELOPMENT.md`.

## Implementation phases

1. **Reproducible configuration**
   - Environment-backed database, JWT, key, CORS, port, and frontend API settings.
   - `.env.example`, Dockerfiles, health checks, and `docker-compose.yml`.

2. **Backend and persistence**
   - Java 21, Spring Boot 3.5.3, PostgreSQL 16, Flyway V1–V4, OpenAPI, and Actuator.
   - Synthetic organizations, patient, accounts, transfer and consent records, provider evidence, and read-only auditor identity.

3. **Consent-aware FHIR R4 exchange**
   - HAPI FHIR R4 generation, parsing, structured validation, consent-scope enforcement, Consent, DocumentReference, Provenance, Practitioner, PractitionerRole, Organization, and AuditEvent records.
   - Exact HL7 v3 ActReason purpose mappings.

4. **Authenticated authorization**
   - Database-backed principal supplies role, organization, and patient scope.
   - Consent state, purpose, actions, resource scope, organizations, patient, dates, and workflow state are checked before delivery and access.

5. **Protected package and auditability**
   - AES-256-GCM payload protection, RSA-OAEP/SHA-256 key wrapping, signatures, digest verification, correlated AuditEvent records, Provenance, and an application-level tamper-evident audit chain.

6. **Role-aware interface**
   - Facility, patient, recipient, and auditor modes with operational tables, filters, detail drawers, confirmations, status feedback, responsive layouts, and accessibility-oriented interaction behavior.

7. **Validation**
   - Backend and frontend test suites.
   - Live successful and blocked workflows.
   - Deterministic 19-screenshot Playwright capture and 11 representative axe scans.
   - Source-only release packaging.

## Recorded validation gates

| Gate | Recorded result |
| --- | --- |
| Backend clean suite | 58 passed; no failures, errors, or skips |
| Backend package | Passed |
| Frontend install, lint, and build | Passed |
| Frontend unit/component tests | 57 passed in 24 files |
| Live approved and blocked workflows | 128 assertions passed |
| Validation screenshot capture | 1 Playwright scenario; 19 PNGs |
| Automated axe scans | 11 scans; zero recorded violations |
| Source release packaging | Passed |

## Claim boundaries

- Synthetic data only; no real patient data is permitted.
- HAPI FHIR R4 validation is not US Core certification.
- The prototype is not production clinical software, a medical device, regulatory approval, or a compliance attestation.
- The application audit chain is tamper-evident, not immutable external storage.
- Automated testing does not replace independent security, accessibility, privacy, or clinical-usability assessment.
