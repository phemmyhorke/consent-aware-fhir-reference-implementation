# Consent-Aware FHIR Exchange — Reference Implementation

> **SYNTHETIC DATA ONLY — NOT FOR CLINICAL USE**

An executable, synthetic-data-only reference implementation demonstrating how patient-directed consent can be evaluated and enforced at the application layer before FHIR R4 information is exchanged between organizations.

The implementation uses a React frontend, Spring Boot backend, PostgreSQL database, and HAPI FHIR R4 to demonstrate bounded patient consent, organization-aware authorization, protected package handling, FHIR validation, and correlated AuditEvent and Provenance records.

This is research and engineering software. It is not production clinical software, a medical device, a regulatory compliance attestation, a certification, or evidence of deployment or adoption by a healthcare organization. Never enter real patient information.

## Start here: Does revoking consent stop access?

Run one synthetic-data evaluation: confirm a receiving organization can open a FHIR R4 record while consent is active, then check that a new access attempt is blocked after consent is revoked. Do not use real patient data.

1. Use the [v1.0.0 release](https://github.com/phemmyhorke/consent-aware-fhir-reference-implementation/releases/tag/v1.0.0) and follow the [Docker setup for that version](https://github.com/phemmyhorke/consent-aware-fhir-reference-implementation/blob/v1.0.0/README.md#quick-start-with-docker-compose).
2. Follow the [demo workflow](https://github.com/phemmyhorke/consent-aware-fhir-reference-implementation/blob/v1.0.0/README.md#demonstration-workflow) with the [seeded demo accounts](https://github.com/phemmyhorke/consent-aware-fhir-reference-implementation/blob/v1.0.0/README.md#demo-accounts). Approve consent, deliver the record, and confirm that the receiving organization can open it.
3. Revoke consent as the synthetic patient. Try to open the record again as the receiving organization. Access should be blocked. Check the audit timeline for the decision.

This tests subsequent access through the prototype. It does not show that revocation removes copies already obtained outside it.

**Citing this work:** Cite the [Frontiers in Digital Health paper](https://doi.org/10.3389/fdgth.2026.1953969) for the broader architecture and identify the exact software release if you evaluated or reused the implementation. See [citation metadata](CITATION.cff).

## The problem this project explores

FHIR R4 provides a structured way to represent a patient's consent directive. Representing consent, however, is different from enforcing it.

This implementation focuses on that enforcement boundary.

Before protected information can be delivered or accessed, the application evaluates whether the request is permitted for the specific patient, requesting organization, recipient organization, purpose of use, resource scope, consent period, and current consent status.

The goal is not only to demonstrate that an authorized exchange succeeds. It is also to demonstrate that exchanges which should not proceed are blocked in a traceable and testable way.

## What the implementation demonstrates

- Patient-directed consent approval, denial, expiration, and revocation
- Organization-aware authentication and authorization
- Purpose-of-use and FHIR resource-scope enforcement
- HAPI FHIR R4 Bundle generation, parsing, and validation
- Protected inter-organizational package delivery and integrity verification
- FHIR AuditEvent and Provenance generation
- Role-aware facility, patient, recipient, and auditor experiences
- Negative authorization paths for revoked, denied, expired, unauthenticated, wrong-organization, and out-of-scope requests
- Reproducible automated and live-workflow validation

## Visual walkthrough

### 1. Patient reviews a scoped consent request

![Patient consent review](artifacts/validation-evidence/hd/03-patient-consent-review.png)

### 2. Revoked consent blocks subsequent access

![Access blocked after revocation](artifacts/validation-evidence/hd/11-access-blocked-after-revocation.png)

### 3. Decisions and system activity remain auditable

![Audit timeline](artifacts/validation-evidence/hd/14-audit-timeline.png)

## Architecture

```mermaid
flowchart LR
    U["Facility, patient, or auditor browser"] --> F["Role-aware React workspace"]
    F -->|"JWT API calls"| B["Spring Boot API"]
    B --> I["Database-backed authenticated principal"]
    B --> C["Consent and object authorization"]
    B --> V["HAPI FHIR R4 validation"]
    B --> E["Protected transfer package"]
    B --> A["FHIR AuditEvent and application audit trail"]
    I --> P[("PostgreSQL")]
    C --> P
    E --> P
    A --> P
```

JWT `sub` identifies a database-backed user. The backend reloads role and organization or patient scope from PostgreSQL rather than trusting browser-supplied identity fields. Role-specific navigation is a usability aid; backend authorization remains authoritative.

## Validation at a glance

Recorded validation results are summarized in [TEST_REPORT.md](TEST_REPORT.md):

- **58 backend tests passed** with no failures, errors, or skips
- **57 frontend tests passed** across 24 files
- **4 role logins**, all **5 purpose mappings**, and **128 live-workflow assertions** passed
- **1 deterministic Playwright scenario** produced **19 lossless screenshots**
- **11 representative axe scans** recorded zero critical or serious blocking violations and zero total violations in the tested DOM states

The live workflow verifier exercises successful exchange as well as denied, expired, and revoked consent; wrong-organization access; invalid-FHIR behavior; and read-only auditor restrictions. Modified-package rejection is covered by backend integration testing.

Automated axe checks are not an accessibility certification and do not replace keyboard, zoom/reflow, screen-reader, high-contrast, cognitive, or clinical-usability review.

## Technology baseline

- Java 21
- Spring Boot 3.5.3
- HAPI FHIR R4 8.10.0
- PostgreSQL 16
- React 18 and Vite
- Node.js 22 LTS with npm 10+
- Vitest, Playwright, and axe-core

## Quick start with Docker Compose

Prerequisite: Docker Engine or Docker Desktop with Compose v2.

```bash
cp .env.example .env
docker compose --env-file .env up --build
```

Open:

- Application: <http://localhost:3000>
- Backend health: <http://localhost:8080/actuator/health>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- Swagger UI: <http://localhost:8080/swagger-ui.html>

Stop or reset the synthetic stack:

```bash
docker compose --env-file .env down

# Optional destructive reset of local synthetic data
docker compose --env-file .env down -v
docker compose --env-file .env up --build
```

Never reuse `.env.example` values outside an isolated local demonstration.

## Demo accounts

All seeded accounts use password `demo-password`.

| Persona | Login | Role mode |
| --- | --- | --- |
| Facility A | `facility.a@synthetic.example` | Create requests, validate, and deliver |
| Synthetic patient | `patient@synthetic.example` | Approve, deny, and revoke consent |
| Facility B | `facility.b@synthetic.example` | Authorize and access delivered packages |
| System auditor | `auditor@synthetic.example` | Read-only audit and readiness review |

`SYSTEM_AUDITOR` mutation attempts are rejected by the API.

## Demonstration workflow

1. Sign in as Facility A and request the seeded synthetic patient record for Facility B.
2. Sign in as the patient and review requester, recipient, purpose, actions, resource scope, clinical-data dates, and consent dates.
3. Approve or deny the request; approved consent can later be revoked.
4. Return as Facility A and choose **Validate & deliver**.
5. Sign in as Facility B and choose **Authorize & view**.
6. Review the correlated audit timeline and read-only system-auditor views.

Denied, expired, and revoked consent is blocked. Wrong-organization and unauthenticated access is blocked. Invalid FHIR cannot be delivered, and modified package content fails integrity verification.

## Run applications locally without containerizing them

Prerequisites: Java 21, Node.js 22 LTS, npm 10+, and PostgreSQL 16.

Start PostgreSQL:

```bash
cp .env.example .env
docker compose --env-file .env up -d postgres
```

Start the backend in a second terminal:

```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
set -a
source ../.env
set +a
export DB_URL="jdbc:postgresql://localhost:${POSTGRES_PORT:-5432}/${POSTGRES_DB:-synthetic_exchange}"
./mvnw spring-boot:run
```

On platforms without `/usr/libexec/java_home`, set `JAVA_HOME` directly to a Java 21 installation.

Start the frontend in a third terminal:

```bash
cd frontend
npm ci
VITE_API_URL=/api VITE_PROXY_TARGET=http://localhost:8080 npm run dev -- --host 0.0.0.0
```

Open <http://localhost:5173>. Flyway applies migrations V1 through V4 automatically.

## Build and test

Backend:

```bash
cd backend
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
./mvnw clean test
./mvnw -DskipTests package
```

Frontend:

```bash
cd frontend
npm ci
npm run lint
npm run test:run
npm run build
```

Repeat the synthetic API workflow while PostgreSQL and both applications are running:

```bash
./scripts/verify-live-workflows.sh
```

## Validation screenshots

List the Playwright suite without creating screenshots:

```bash
./scripts/capture-validation-evidence.sh --list
```

After confirming frontend/backend integration, run the isolated capture:

```bash
VALIDATION_CAPTURE_CONFIRMED=1 ./scripts/capture-validation-evidence.sh
```

Verify the packaged screenshot set:

```bash
./scripts/capture-validation-evidence.sh --verify
```

Validated outputs:

- `artifacts/validation-evidence/hd/` — exactly 19 PNG files
- `artifacts/validation-evidence/SCREENSHOT_MANIFEST.json` — dimensions, sizes, hashes, roles, workflow states, and capture settings
- `artifacts/validation-evidence/axe-results.json` — automated accessibility scan records
- `VALIDATION_SCREENSHOT_INDEX.md` — screenshot descriptions and limitations

## Repository structure

- `DOCUMENTATION_INDEX.md` — navigation index for the release documentation
- `PROJECT_PROVENANCE.md` — public-repository, evidence, privacy, and versioning boundaries
- `ACADEMIC_ORIGIN.md` — 2024 academic foundation and progression into the current implementation
- `PROJECT_DESIGN_AND_AUTHORSHIP.md` and `AI_ASSISTED_DEVELOPMENT.md` — design, implementation direction, validation responsibility, and development-tooling record
- `backend/` — Spring Boot service, PostgreSQL/Flyway persistence, HAPI FHIR R4 processing, authorization, protected package handling, auditability, and integration tests
- `frontend/` — React/Vite role-aware interface and component tests
- `artifacts/validation-evidence/` — 19 lossless validation screenshots, a screenshot manifest, and automated axe results
- `scripts/` — repeatable workflow verification, screenshot capture, manifest verification, and clean release packaging

## Create a clean source release

```bash
./scripts/create-release.sh
```

The default output is `consent-aware-fhir-exchange-prototype-v1.0.0.tgz`. The release builder uses an explicit source allowlist and excludes local environments, dependencies, build output, credentials, logs, database state, temporary files, and nested archives.

## Consent and FHIR R4 semantics

Request purposes map to HL7 v3 ActReason codes:

| Application purpose | ActReason code |
| --- | --- |
| `TREATMENT` | `TREAT` |
| `CARE_COORDINATION` | `COC` |
| `PATIENT_REQUEST` | `PATRQT` |
| `PAYMENT` | `HPAYMT` |
| `HEALTHCARE_OPERATIONS` | `HOPERAT` |

The generated R4 Consent uses the project-specific **Patient-Directed Electronic Information Exchange Consent** policy. It includes a custodian, requester and recipient participation, actions, purpose, provision period, clinical `dataPeriod`, verification, a DocumentReference consent-decision source, and linked Provenance.

Selectable synthetic clinical resources are Patient, Encounter, Observation, and Condition. Supporting resources such as Bundle, Consent, Provenance, Practitioner, PractitionerRole, Organization, DocumentReference, and AuditEvent are generated where required by the workflow.

This project claims HAPI FHIR R4 parsing and validation only. It does not claim US Core conformance, production terminology validation, or conformance to an organization-specific implementation guide.

## Security and operational boundaries

- Use only supplied synthetic data and accounts.
- The local demo does not configure production TLS or enterprise identity federation.
- The application audit chain is tamper-evident; it is not immutable external logging.
- Prototype key custody is not a substitute for managed KMS/HSM controls.
- Automated accessibility checks are not an external WCAG certification.
- The repository has not been clinically validated or approved for regulated deployment.
- Bounded patient-directed consent is implemented for adult, self-directed synthetic scenarios only.
- Minors, delegated or surrogate consent, and guardianship arrangements are not implemented.
- Emergency or break-glass override is not implemented.
- Jurisdiction-specific consent adjudication is not implemented; no state-law or cross-jurisdiction rule engine is present.
- Comprehensive sensitivity segmentation, including behavioral health, substance use, HIV status, and reproductive-care categories, is not implemented.

See [SECURITY.md](SECURITY.md), [IMPLEMENTATION_REPORT.md](IMPLEMENTATION_REPORT.md), and [frontend/UI_DEMONSTRATION.md](frontend/UI_DEMONSTRATION.md) for more detail.

## Project provenance, authorship, and academic foundation

### Project design and authorship

I, **Femi Oke**, conceived and designed the project concept, system architecture, bounded consent model, organization-aware authorization requirements, validation strategy, and release scope. I directed implementation, integration, testing, documentation, and release approval.

See [`PROJECT_DESIGN_AND_AUTHORSHIP.md`](PROJECT_DESIGN_AND_AUTHORSHIP.md) and [`AUTHORS.md`](AUTHORS.md).

### AI-assisted development

AI-assisted software-engineering tools supported code drafting, refactoring, test development, documentation, and interface iteration under my direction. I reviewed, revised, integrated, tested, and approved the resulting work.

See [`AI_ASSISTED_DEVELOPMENT.md`](AI_ASSISTED_DEVELOPMENT.md).

### Academic foundation

This implementation continues the healthcare-data interoperability project direction I began in 2024 through my Western Illinois University M.S. in Computer Science graduate project. The contemporaneous proposal focused on secure FHIR-based data integration, patient-controlled information sharing, encryption, consent, interoperability, implementation, testing, and validation.

See [`ACADEMIC_ORIGIN.md`](ACADEMIC_ORIGIN.md), [`PROJECT_PROVENANCE.md`](PROJECT_PROVENANCE.md), and the privacy-redacted proposal in [`docs/academic-origin/`](docs/academic-origin/).

## License

Licensed under the Apache License 2.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
