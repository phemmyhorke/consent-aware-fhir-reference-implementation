# Consent-Aware FHIR Exchange Prototype UI and Consent-Semantics Redesign

Date: 2026-07-18  
Scope: authoritative `frontend/`, related FHIR/consent backend semantics, synthetic workflows, accessibility engineering, and deterministic visual evidence

## Outcome

The final implementation refines the application into a restrained enterprise healthcare exchange workspace while preserving the executable synthetic transfer workflow and API compatibility. The layout is operational rather than promotional, the patient workflow is decision-first, and the auditor experience is visibly read-only.

The final automated and execution evidence gates completed:

- backend: 58 tests passed with no failures, errors, or skips;
- Playwright: one scenario passed and produced the exact 19 lossless PNG screenshots, refreshed at `2026-07-18T12:07Z`; and
- automated axe: 11 scans completed with zero critical or serious blocking violations and zero total recorded violations.

## Design direction

The interface avoids commercial-EHR imitation, oversized gradient heroes, decorative marketing copy, excessive pills, and grids of indistinguishable rounded cards.

- Native system font stack; no network or unbundled Inter dependency.
- Clinical teal, slate, white, and quiet neutral surfaces with restrained semantic colors.
- 8 px spacing scale, 6–10 px radii, subtle borders, and low-elevation shadows.
- Original restrained exchange mark and wordmark with a consistent Lucide SVG icon vocabulary.
- Persistent desktop navigation, compact utility bar, breadcrumb/title region, synthetic-data banner, and identity/organization menu.
- Tables for operational transfer, consent, package, and audit records; metric cards are limited to key summaries.
- Responsive navigation drawer and labelled record-style reflow at narrow widths.

Styles are separated into token, base, layout, and component layers so spacing, typography, color, focus, elevation, and role treatments remain consistent.

## Application shell and role modes

The information architecture uses the role-permitted subset of:

1. Overview
2. Transfer requests
3. Consent decisions
4. Received packages
5. Audit records
6. FHIR validation
7. System readiness

Role modes share the same structure and status semantics but use restrained accents and task emphasis:

| Mode | Product emphasis | Authorization boundary |
| --- | --- | --- |
| Requesting or receiving facility | Compact operational tables, validation, delivery, and access evidence | Organization is derived from the authenticated principal |
| Patient | Pending decisions first, plain-language scope and consequences, technical evidence second | Only the authenticated patient can decide or revoke their consent |
| System auditor | Read-only cross-organization evidence, filters, details, and readiness denominators | Mutation controls are omitted and backend mutations are rejected |

Repeated version/prototype labels were reduced while the single visible synthetic-data warning remains persistent.

## Operational workspace changes

Transfer, consent, received-package, validation, audit, and readiness workspaces provide:

- accessible operational tables with compact row density instead of record-card grids;
- responsive collapsible status, purpose, organization, date, and text filters where relevant;
- plain-language labels with technical purpose/FHIR codes as secondary information;
- side-panel details with lifecycle, audit, and FHIR tabs plus a persistent action footer;
- raw FHIR JSON behind progressive disclosure;
- confirmation dialogs for approve, deny, and revoke;
- disabled busy actions and duplicate-submission guards;
- toast and ARIA status/alert announcements;
- skeleton loading, useful empty states, and explicit blocked-access explanations;
- a queue-first FHIR validation workspace that presents requests awaiting action before the technical validator;
- flatter readiness evidence registers instead of nested card stacks;
- bounded initial auditor tables instead of a multi-thousand-pixel unpaginated surface; and
- CSS safeguards against document-level horizontal overflow.

## Patient consent review

The patient review presents decision-relevant information before technical payload evidence:

- requester and recipient organization;
- plain-language purpose and exact HL7 v3 ActReason code;
- disclose and access actions;
- selected clinical resource categories and explanations;
- consent effective and expiration dates;
- clinical `dataPeriod`;
- what approval permits; and
- what denial or later revocation prevents while preserving audit evidence.

Approve, deny, and revoke require distinct confirmation steps. Buttons disable while a request is pending to prevent duplicate decisions.

## Consent and FHIR semantic corrections

Purpose is strongly typed:

| Application purpose | HL7 v3 ActReason |
| --- | --- |
| `TREATMENT` | `TREAT` |
| `CARE_COORDINATION` | `COC` |
| `PATIENT_REQUEST` | `PATRQT` |
| `PAYMENT` | `HPAYMT` |
| `HEALTHCARE_OPERATIONS` | `HOPERAT` |

Generated Consent evidence uses the project policy:

```text
URI:     https://synthetic.example/policy/patient-directed-exchange
system:  https://synthetic.example/fhir/CodeSystem/consent-policy
code:    patient-directed-exchange
display: Patient-Directed Electronic Information Exchange Consent
```

The resource has one custodian in `Consent.organization`; resolvable requester and recipient PractitionerRole/Organization actors; disclose/access actions; exact purpose; provision period; clinical `dataPeriod`; verification; a DocumentReference decision source; and linked Provenance. This is patient-directed exchange evidence and is not presented as a universal HIPAA authorization.

Only generated clinical categories are selectable: Patient, Encounter, Observation, and Condition. The UI distinguishes those from automatically generated evidence resources and additional R4 types accepted only for validation. Planned generation types remain disabled.

The validation workspace reports grouped error, warning, and information counts with resource/path context. The principal generated Bundle was observed with zero errors and zero warnings. Three non-blocking HAPI `Unknown element 'author'` startup messages originate from a third-party bundled validation resource; they are not generated-Bundle validation warnings. The application claims HAPI FHIR R4 validation, not US Core conformance.

## Readiness transparency

The readiness UI uses flat evidence-register rows and displays each percentage with its numerator and denominator. Empty denominators are represented as unavailable evidence, not 100%. Generated types, additional accepted validation types, and total validator-handled types are shown separately; the implemented counts are 11 generated/factory-emitted types, 8 additional accepted types, and 19 handled types.

## Accessibility implementation

The implementation targets WCAG 2.2 AA, but no conformance certification is claimed.

Implemented engineering measures include:

- semantic `main`, `nav`, `aside`, heading, table/caption, dialog, tab, status, and alert structures;
- keyboard-operable navigation, filters, row actions, tabs, disclosures, drawers, and dialogs;
- visible `:focus-visible` treatment and practical touch targets;
- labelled dialogs/drawers, Escape and cancel behavior, focus containment, and focus restoration;
- ARIA status and alert announcements;
- reduced-motion handling;
- non-color labels/icons for status;
- responsive table-to-record reflow and contained overflow;
- workspace-change page-scroll reset followed by focus placement on the main content heading; and
- busy and disabled states that remain programmatically determinable.

The deterministic pipeline ran axe against 11 representative states spanning login, facility, patient, auditor, consent review, validation, authorized access, audit, and readiness. `axe-results.json` confirms that every scan has zero critical or serious blocking violations; all 11 `violations` arrays are also empty.

Automated axe testing has material limitations. It can detect only rules exposed in the rendered states it scans; it cannot confirm task comprehension, focus order in every path, screen-reader quality, 200%/400% zoom and reflow, platform high-contrast behavior, cognitive accessibility, clinical usability, or full WCAG 2.2 AA conformance. Those remain manual/user-test responsibilities.

## Automated and runtime evidence

| Check | Current evidence |
| --- | --- |
| Backend clean suite on Java 21 | **58 passed; 0 failures, 0 errors, 0 skipped** |
| Backend executable package | Passed; executable Spring Boot JAR produced |
| Frontend lockfile installation | Passed |
| Frontend ESLint | Passed |
| Frontend Vitest | **57 tests passed in 24 files** |
| Frontend production build | Passed |
| PostgreSQL/Flyway | Compose-backed PostgreSQL 16.14 healthy on `127.0.0.1:5433`; V1–V4 validated; schema version 4 |
| Spring Boot host runtime | Port 8080; health `UP` |
| Vite host runtime | Port 5173; HTTP 200 |
| Final live verifier | 4 role logins, 5 purpose transfers, 128 assertions passed |
| Playwright validation screenshots | 1 scenario passed; exact 19 PNGs generated and manifest-validated |
| Automated axe checks | 11 scans; 0 critical/serious blocking violations; 0 total violations recorded |

## Changed implementation areas

Backend consent, FHIR, audit, and readiness areas:

- `backend/src/main/java/com/syntheticexchange/service/SyntheticFhirFactory.java`
- `backend/src/main/java/com/syntheticexchange/service/FhirService.java`
- `backend/src/main/java/com/syntheticexchange/service/AuditService.java`
- `backend/src/main/java/com/syntheticexchange/service/ExchangeWorkflowService.java`
- `backend/src/main/java/com/syntheticexchange/dto/ReadinessResponse.java`
- `backend/src/main/java/com/syntheticexchange/dto/AuditEventResponse.java`
- `backend/src/main/resources/db/migration/V4__consent_source_and_organization_evidence.sql`
- affected authentication, role, workflow, FHIR, envelope, and audit integration tests

Frontend role and accessibility areas:

- `frontend/src/components/` shell, tables, filters, drawers, dialogs, notifications, skeletons, tabs, and FHIR viewers
- `frontend/src/features/` role-based workspaces
- `frontend/src/styles/tokens.css`
- `frontend/src/styles/base.css`
- `frontend/src/styles/layout.css`
- `frontend/src/styles/components.css`
- affected component and workspace tests

Deterministic evidence areas:

- `frontend/playwright.validation.config.ts`
- `frontend/e2e/validation-evidence.e2e.ts`
- `scripts/capture-validation-evidence.sh`
- `scripts/validation-evidence-manifest.mjs`

## Required 19-screenshot set

Status: **captured and machine-validated**. The current screenshot set was refreshed at `2026-07-18T12:07Z`. The Playwright report records one passed scenario with no unexpected, skipped, or flaky tests, and the manifest records exactly 19 lossless PNGs.

The verified capture contains exactly these PNGs:

| # | Filename | Validation intent |
| ---: | --- | --- |
| 0 | `00-login.png` | Synthetic-only login and seeded role choices |
| 1 | `01-facility-overview.png` | Facility A operational overview |
| 2 | `02-scoped-transfer-request.png` | Patient, recipient, purpose, actions, scope, and dates |
| 3 | `03-patient-consent-review.png` | Decision-first patient review |
| 4 | `04-approved-consent-details.png` | Approved bounded consent |
| 5 | `05-denied-consent.png` | Denied consent state |
| 6 | `06-revoked-consent.png` | Revoked consent and future-access consequence |
| 7 | `07-fhir-validation-zero-warnings.png` | Zero-error, zero-warning R4 validation result |
| 8 | `08-encrypted-signed-delivery.png` | Protected delivered package before access |
| 9 | `09-authorized-recipient-access.png` | Facility B authorized access evidence |
| 10 | `10-fhir-bundle-summary.png` | Clinical summary with secondary JSON disclosure |
| 11 | `11-access-blocked-after-revocation.png` | Revoked-consent enforcement |
| 12 | `12-access-blocked-wrong-organization.png` | Wrong-organization authorization denial |
| 13 | `13-auditor-overview.png` | Read-only auditor mode |
| 14 | `14-audit-timeline.png` | Transfer-correlated audit timeline |
| 15 | `15-audit-event-hash-details.png` | AuditEvent, consent, correlation, and hash evidence |
| 16 | `16-system-readiness-with-denominators.png` | Transparent readiness numerators/denominators |
| 17 | `17-patient-mobile-consent-review.png` | 430×932 patient review at 3× density |
| 18 | `18-role-modes-comparison.png` | Equal-scale uncropped facility/patient/auditor comparison |

Desktop captures must be 3200 physical pixels wide and at least 2000 pixels high, representing 1600×1000 CSS pixels at 2×. The mobile capture must be exactly 1290×2796, representing 430×932 at 3×. The manifest validates PNG chunks/CRC, dimensions, byte size, SHA-256, authenticated role, workflow state, application version, locale, timezone, and capture settings.

All 19 files passed the manifest's machine validation for exact filenames, PNG chunks/CRC, dimensions, byte size, SHA-256, role/workflow metadata, and capture configuration. Automated evidence does not substitute for independent manual review of loading state, clipping, readability, or synthetic-only content.

## Remaining limitations

- Synthetic-only local demonstration; no real patient data is permitted.
- No US Core, production terminology, clinical, regulatory, or accessibility certification is claimed.
- Automated axe evidence passed its configured critical/serious gate but cannot replace manual accessibility review.
- Final responsive/zoom, multi-platform screen-reader, and high-contrast checks remain handoff activities.
- Backend, frontend, live verifier, deterministic capture, manifest, automated axe, design-QA, and clean 207-file release-packaging gates passed.

See [frontend/UI_DEMONSTRATION.md](frontend/UI_DEMONSTRATION.md) for the role walkthrough and [TEST_REPORT.md](TEST_REPORT.md) for execution evidence.
