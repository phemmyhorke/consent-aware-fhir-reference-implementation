# Consent-Aware FHIR Exchange — Reference Implementation

> **SYNTHETIC DATA ONLY — NOT FOR CLINICAL USE**

An executable, synthetic-data-only reference implementation demonstrating how patient-directed consent can be evaluated and enforced at the application layer before FHIR R4 information is exchanged between organizations.

The implementation uses a React frontend, Spring Boot backend, PostgreSQL database, and HAPI FHIR R4 to demonstrate bounded patient consent, organization-aware authorization, protected package handling, FHIR validation, and correlated AuditEvent and Provenance records.

This is research and engineering software. It is not production clinical software, a medical device, a regulatory compliance attestation, a certification, or evidence of deployment or adoption by a healthcare organization. Never enter real patient information.

## Implementation note: platform-independent conformance method

[Read or download the implementation note (PDF, published December 23, 2026)](docs/Consent-Enforcement-Cross-Organization-FHIR-Implementation-Note-2026-12-23.pdf). The note describes the decision checks, evidence requirements, worked synthetic examples, and 17 conformance checks independently of the reference application's technology stack. It is a research and technical evaluation resource, not an assertion of clinical readiness, regulatory compliance, or independent implementation of the entire method. The original v1.0.0 software release remains unchanged.

**PDF SHA-256:** `3b7d7f2005dc91654af0d58c673d70a3d1aab8328f02f67cb8ec6fb367cb3e3f`

**Apply the method to your own synthetic system:** [Evaluation worksheet v0.1 (December 25, 2026)](docs/conformance-worksheet-v0.1.md) and [blank CSV results register](docs/conformance-results-template-v0.1.csv). The worksheet turns the note's 17 checks into example fixtures, expected outcomes and evidence requirements for another implementation; it includes a supplemental positive control. No assessment results are asserted, and the original release and note are unchanged.

## Start here: Does revoking consent stop access?

Run one synthetic-data evaluation: confirm a receiving organization can open a FHIR R4 record while consent is active, then check that a new access attempt is blocked after consent is revoked. Do not use real patient data.

On `main`, follow the [local Docker setup](#quick-start-with-docker-compose) and the [step-by-step walkthrough](#demonstration-workflow) below. For a versioned evaluation, use the [v1.0.0 release](https://github.com/phemmyhorke/consent-aware-fhir-reference-implementation/releases/tag/v1.0.0). The release is unchanged: see the [v1.0.0 setup notes](#running-the-original-v100-release) before starting it.

This tests subsequent access through the prototype. It does not retract copies already obtained outside it.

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
docker compose --progress plain --env-file .env build
docker compose --env-file .env up -d --wait --wait-timeout 180
```

The first build downloads container images and Maven and npm dependencies. Allow several minutes, depending on your connection. The build command shows download progress. The startup command waits for all three services to become healthy. If it times out, check `docker compose --env-file .env ps` and `docker compose --env-file .env logs --tail=50`. Compose on `main` publishes the frontend, backend and database ports only to `127.0.0.1`.

Open:

- Application: <http://localhost:3000>
- Backend health: <http://localhost:8080/actuator/health>
- OpenAPI JSON: <http://localhost:8080/v3/api-docs>
- Swagger UI: <http://localhost:8080/swagger-ui.html>

**If a port is already in use:** Change `FRONTEND_PORT`, `BACKEND_PORT` or `POSTGRES_PORT` in `.env` as needed. If you change the frontend port, also add its exact browser origin to `CORS_ALLOWED_ORIGINS` (for example, `http://localhost:3002` and `http://127.0.0.1:3002`). Use the new host port in your browser. Keep the Compose database URL pointed at `postgres:5432` and the frontend API URL at `/api`; the containers still use their original internal ports.

Stop or reset the synthetic stack:

```bash
docker compose --env-file .env down

# Optional destructive reset of local synthetic data
docker compose --env-file .env down -v
docker compose --env-file .env up -d --wait --wait-timeout 180
```

Never reuse `.env.example` values outside an isolated local demonstration.

### Running the original v1.0.0 release

The tagged Compose file does not bind published ports to loopback. Run `main` for the local-only defaults. If your evaluation requires the original tag, use an isolated environment or make a local-only override for each published port before starting it. Record any local configuration changes with your evaluation. In v1.0.0, the received package table's **Accessed** label records an earlier successful open and does not mean that permission is still active.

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

Use **Demo role shortcuts**, then **Enter synthetic exchange**. To switch roles, close any open details panel with **Close details**, then open the account menu at the top right and choose **Sign out**. Use only the supplied synthetic data.

1. **Facility A → Transfer requests.** Choose **Alex Morgan (Synthetic)** and **Synthetic Specialty Hospital B**. Set the purpose to **Care coordination** so you can distinguish the new request from the seeded Treatment request. Keep the default clinical categories, leave the date overrides blank, and select **Request patient consent**. If repeating the demo, follow the newest request with that purpose.
2. **Synthetic patient → Consent decisions.** Find the new request and select **Review**. Check the recipient, purpose and resource scope. Choose **Approve request**, then **Approve consent** to confirm.
3. **Facility A → FHIR validation.** Find the approved request and select **Validate & deliver**.
4. **Facility B → Received packages.** Select **Authorize & view** for that package. Confirm that it opens and the summary reports verified integrity and successful FHIR R4 Bundle validation.
5. **Synthetic patient → Consent decisions.** Open the approved request with **Review**, choose **Revoke consent**, then confirm.
6. **Facility B → Received packages.** Find the same package and select **Check access**. Expect a message that access was blocked and audited. The consent and transfer show **Revoked**. **Previously accessed** tells you that the package was opened before revocation, not that it can be opened now.
7. **System auditor → Audit records.** Look for **Viewed**, **Consent revoked**, and **Authorization denied** under the same correlation ID. The correlation ID links the three events to the same exchange.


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
VITE_API_URL=/api VITE_PROXY_TARGET=http://localhost:8080 npm run dev -- --host 127.0.0.1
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
