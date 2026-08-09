# Validation Screenshot Index

This index covers the complete deterministic validation screenshot set in `artifacts/validation-evidence/hd`. The set was regenerated on August 9, 2026, against source commit `71f2d9afc083ea5c0d9dad98179ed4cf8e06369f`; `SCREENSHOT_MANIFEST.json` was generated at `2026-08-09T19:56:39.338Z`. The 19 lossless PNG files and their dimensions and SHA-256 values were verified successfully.

Capture profile: desktop screenshots use a 1600 × 1000 CSS-pixel viewport at 2× device scale and are 3200 × 2000 pixels, except the full-page request form at 3200 × 5640. The mobile screenshot uses a 430 × 932 CSS-pixel viewport at 3× device scale and is 1290 × 2796. The role comparison is a 3200 × 2000 composite made from equal-scale application captures.

Accessibility evidence: fresh `artifacts/validation-evidence/axe-results.json`, generated at `2026-08-09T19:56:39.262Z`, contains 11 automated scans across unauthenticated, facility, patient, auditor, and mobile states. It reports 0 total violations and 0 critical/serious blocking violations. This is useful automated validation evidence, not a claim of complete WCAG 2.2 AA conformance; manual keyboard, assistive-technology, zoom/reflow, and announcement testing remain necessary.

Visual review result: all 19 screenshots are readable, internally consistent with their named state, and free of blank, loading, error-page, obvious clipping, and horizontal-overflow defects. Detail drawers intentionally place some content below the captured viewport, and the long request form is necessarily dense when reduced to fit a document page.

## Screenshot 00 — Synthetic exchange sign-in

- **File / dimensions:** `00-login.png` — 3200 × 2000.
- **Description:** Restrained sign-in screen with the synthetic-only warning, masked password, version label, and four seeded role shortcuts.
- **Demonstrates:** A clear unauthenticated entry point and explicit separation of Facility A, Facility B, patient, and system-auditor demo identities.
- **Supporting source/service:** `frontend/src/components/LoginPage.jsx`, `frontend/src/auth/AuthContext.jsx`, `frontend/src/api/client.js`, and `backend/src/main/java/com/syntheticexchange/web/auth/AuthController.java` (`POST /api/auth/login`).
- **Known limitation:** This is a synthetic demonstration login with seeded credentials; it does not represent a production identity provider, MFA, or account-recovery flow.

## Screenshot 01 — Facility operational overview

- **File / dimensions:** `01-facility-overview.png` — 3200 × 2000.
- **Description:** Facility A overview with role-specific navigation, current transfer and consent counts, a primary next action, and lifecycle summaries.
- **Demonstrates:** A task-oriented facility workspace that prioritizes approved requests ready for FHIR validation and delivery.
- **Supporting source/service:** `frontend/src/features/OverviewWorkspace.jsx`, `frontend/src/components/Dashboard.jsx`, `frontend/src/components/AppShell.jsx`, and `ExchangeWorkflowService` through `GET /api/transfers`, `GET /api/consents`, and `GET /api/dashboard/readiness`.
- **Known limitation:** Counts are a deterministic seeded snapshot, not a streaming operational monitor, and the lower recent-activity section continues below the captured viewport.

## Screenshot 02 — Scoped transfer-request draft

- **File / dimensions:** `02-scoped-transfer-request.png` — 3200 × 5640 full-page capture.
- **Description:** Complete request form showing patient, recipient, typed purpose, fixed permitted actions, generated versus planned resource categories, clinical-data dates, consent dates, review summary, filters, and the transfer table.
- **Demonstrates:** A bounded data-minimization workflow with `CARE_COORDINATION` mapped to HL7 v3 ActReason `COC` and unavailable synthetic resource types visibly disabled as planned.
- **Supporting source/service:** `frontend/src/features/FacilityAWorkspace.jsx`, `frontend/src/components/TransferTable.jsx`, `frontend/src/constants.js`, `PurposeOfUse.java`, `TransferCreateRequest.java`, and `ExchangeWorkflowService` through `POST /api/transfers` and `GET /api/fhir/resource-type-catalog`.
- **Known limitation:** The screenshot records a populated draft before submission; because it is a long full-page image, fine text will be small when the entire image is displayed at once.

## Screenshot 03 — Pending patient consent review

- **File / dimensions:** `03-patient-consent-review.png` — 3200 × 2000.
- **Description:** Pending consent drawer showing requester, recipient, healthcare-operations purpose, permitted actions, clinical categories, evidence disclosure, and effective/expiration dates.
- **Demonstrates:** Decision-first, plain-language review of who will receive what information, why it is requested, and how long permission applies.
- **Supporting source/service:** `frontend/src/features/PatientWorkspace.jsx`, `frontend/src/components/ConsentTable.jsx`, `frontend/src/components/DetailDrawer.jsx`, `ConsentResponse.java`, and `ExchangeWorkflowService` through `GET /api/consents`.
- **Known limitation:** Decision controls are below the captured desktop fold; the screenshot cannot by itself verify focus trapping, keyboard order, or live-region announcements.

## Screenshot 04 — Approved consent details

- **File / dimensions:** `04-approved-consent-details.png` — 3200 × 2000.
- **Description:** Approved patient-directed request with the same bounded recipient, action, resource, clinical-period, and consent-period details retained after decision.
- **Demonstrates:** A durable approved state and the specific `PATIENT_REQUEST` to `PATRQT` purpose semantics without relabeling the exchange as a generic HIPAA authorization.
- **Supporting source/service:** `PatientWorkspace.jsx`, `ConsentTable.jsx`, `PurposeOfUse.java`, `ConsentGuard.java`, and `ExchangeWorkflowService` through `POST /api/consents/{consentId}/decision`.
- **Known limitation:** The resulting state is shown, but the approval confirmation dialog, network response, and full generated FHIR Consent JSON are outside this frame.

## Screenshot 05 — Denied consent details

- **File / dimensions:** `05-denied-consent.png` — 3200 × 2000.
- **Description:** Denied payment-purpose request with requester, recipient, actions, scope, and dates preserved for review.
- **Demonstrates:** A distinct denial state and the correct `PAYMENT` to `HPAYMT` purpose mapping.
- **Supporting source/service:** `PatientWorkspace.jsx`, `ConsentTable.jsx`, `PurposeOfUse.java`, `ConsentGuard.java`, and `ExchangeWorkflowService` through `POST /api/consents/{consentId}/decision`.
- **Known limitation:** This state view does not itself show a failed delivery/access attempt or HTTP status; denial enforcement is covered by workflow tests and the separate blocked-access screenshots.

## Screenshot 06 — Revoked consent details

- **File / dimensions:** `06-revoked-consent.png` — 3200 × 2000.
- **Description:** Revoked healthcare-operations consent with its original exchange scope and permission period still visible.
- **Demonstrates:** Revocation as a distinct post-approval state and correct `HEALTHCARE_OPERATIONS` to `HOPERAT` coding.
- **Supporting source/service:** `PatientWorkspace.jsx`, `ConsentTable.jsx`, `ConsentGuard.java`, and `ExchangeWorkflowService` through `POST /api/consents/{consentId}/revoke`.
- **Known limitation:** The screenshot shows the consent record after revocation; the recipient-side block and its audit evidence appear in Screenshots 11 and 12 rather than in this drawer.

## Screenshot 07 — Zero-issue FHIR R4 validation

- **File / dimensions:** `07-fhir-validation-zero-warnings.png` — 3200 × 2000.
- **Description:** Transfer FHIR-data tab showing a passed synthetic Bundle with 0 errors, 0 warnings, 0 informational issues, 14 resources, and a progressive-disclosure JSON action.
- **Demonstrates:** The application-level HAPI FHIR R4 validation result used before delivery and the generated provider, clinical, consent, source, and provenance resource mix.
- **Supporting source/service:** `frontend/src/features/FhirValidationWorkspace.jsx`, `frontend/src/components/ValidationResults.jsx`, `FhirService.java`, `SyntheticFhirFactory.java`, and `ExchangeWorkflowService` through `POST /api/transfers/{transferId}/validate-and-deliver` and `POST /api/fhir/validate`.
- **Known limitation:** “Zero warnings” refers to the returned Bundle validation issues, not to every Spring/HAPI process log message or to conformance against an unclaimed implementation guide such as US Core.

## Screenshot 08 — Encrypted and signed delivery evidence

- **File / dimensions:** `08-encrypted-signed-delivery.png` — 3200 × 2000.
- **Description:** Delivered-before-access lifecycle showing completed validation, recipient, timestamps, AES-256-GCM envelope protection, RSA-OAEP-256 key wrapping, RSA signature, and SHA-256 Bundle digest.
- **Demonstrates:** Protection evidence is recorded before recipient access and the package remains at “Accessed: Not recorded.”
- **Supporting source/service:** `frontend/src/components/TransferDetail.jsx`, `frontend/src/components/StatusStepper.jsx`, `EnvelopeCryptoService.java`, `OrganizationKeyService.java`, and `ExchangeWorkflowService.validateAndDeliver`.
- **Known limitation:** The UI summarizes persisted cryptographic evidence; independent algorithm/key validation and ciphertext inspection require backend tests or lower-level evidence, not a screenshot.

## Screenshot 09 — Authorized recipient access

- **File / dimensions:** `09-authorized-recipient-access.png` — 3200 × 2000.
- **Description:** Facility B received-package drawer with sender, patient, purpose, approved consent, accessed state, integrity and FHIR checks, and resource counts.
- **Demonstrates:** Successful content access after authenticated recipient, consent, digest, signature, and FHIR validation checks.
- **Supporting source/service:** `frontend/src/features/FacilityBWorkspace.jsx`, `frontend/src/components/TransferDetail.jsx`, `ConsentGuard.java`, `EnvelopeCryptoService.java`, and `ExchangeWorkflowService.access` through `POST /api/transfers/{transferId}/access`.
- **Known limitation:** The drawer is the primary evidence and obscures the underlying list; the screenshot does not expose the authenticated JWT claims or individual verification calls.

## Screenshot 10 — Authorized FHIR Bundle summary

- **File / dimensions:** `10-fhir-bundle-summary.png` — 3200 × 2000.
- **Description:** FHIR-data tab presenting resource categories and counts for the accessed package while retaining raw JSON behind progressive disclosure.
- **Demonstrates:** Clinical information is summarized in plain language before exposing technical FHIR data, including Practitioner/PractitionerRole and provenance evidence.
- **Supporting source/service:** `frontend/src/components/TransferDetail.jsx`, `frontend/src/components/FhirJsonViewer.jsx`, `SyntheticFhirFactory.java`, and the Bundle returned by `ExchangeWorkflowService.access`.
- **Known limitation:** Raw Bundle JSON is intentionally collapsed, so exact references, codings, and narratives are not visible in this frame.

## Screenshot 11 — Access blocked after revocation

- **File / dimensions:** `11-access-blocked-after-revocation.png` — 3200 × 2000.
- **Description:** Facility B received-packages view showing a prominent, dismissible “Access blocked and audited” alert above the revoked transfer row.
- **Demonstrates:** Revoked consent prevents access even for the intended recipient, while the record retains delivered-integrity and FHIR-validation evidence.
- **Supporting source/service:** `frontend/src/components/BlockedAccess.jsx`, `frontend/src/features/FacilityBWorkspace.jsx`, `ConsentGuard.java`, and `ExchangeWorkflowService.access`.
- **Known limitation:** The visual state does not show the underlying HTTP error payload or the associated audit-record and hash-chain details; those are verified separately.

## Screenshot 12 — Wrong-organization authorization denial

- **File / dimensions:** `12-access-blocked-wrong-organization.png` — 3200 × 2000.
- **Description:** Read-only auditor detail for an authorization-denied event with organization mismatch reason, actor, organization, purpose, consent reference, target identifier, and audit-chain hashes.
- **Demonstrates:** Access uses authenticated organization identity and records a distinct `ACCESS_ORGANIZATION_MISMATCH` outcome when the caller is not the authorized recipient.
- **Supporting source/service:** `frontend/src/features/AuditorWorkspace.jsx`, `frontend/src/components/DetailDrawer.jsx`, `AuditService.java`, `ExchangeWorkflowService.access`, and `GET /api/audits/chain`.
- **Known limitation:** The screenshot shows the persisted denial evidence, not the initiating caller screen or request headers; only the visible portion of the AuditEvent panel is captured.

## Screenshot 13 — Read-only system-auditor overview

- **File / dimensions:** `13-auditor-overview.png` — 3200 × 2000.
- **Description:** Auditor-only overview with explicit read-only assurance, audit totals, verified-chain status, denied outcomes, and latest recorded events.
- **Demonstrates:** A reachable `SYSTEM_AUDITOR` experience with no create, approve, revoke, deliver, access, or modify actions.
- **Supporting source/service:** `frontend/src/features/OverviewWorkspace.jsx`, `frontend/src/features/AuditorWorkspace.jsx`, `AppShell.jsx`, `SecurityConfig.java`, `UserRole.java`, and the auditor-scoped audit/readiness APIs.
- **Known limitation:** Absence of mutation controls is visible, but backend role enforcement and full keyboard traversal require automated integration and manual interaction tests beyond the screenshot.

## Screenshot 14 — Correlated transfer audit timeline

- **File / dimensions:** `14-audit-timeline.png` — 3200 × 2000.
- **Description:** Transfer audit tab with a chronological sequence from request and consent through authorization, FHIR validation, encryption, upload, and delivery, plus verified hash-chain status.
- **Demonstrates:** Stable correlation of consent and transfer lifecycle events in a human-readable timeline.
- **Supporting source/service:** `frontend/src/components/AuditTimeline.jsx`, `frontend/src/components/TransferDetail.jsx`, `AuditService.java`, and `GET /api/transfers/{transferId}/audits`.
- **Known limitation:** The lower timeline continues below the viewport, so the frame does not display every event description at once; the panel must be scrolled for the complete record.

## Screenshot 15 — AuditEvent and hash details

- **File / dimensions:** `15-audit-event-hash-details.png` — 3200 × 2000.
- **Description:** Auditor event drawer with actor, organization, purpose, consent and target references, correlation ID, previous/current hashes, recorded detail, and expanded FHIR AuditEvent JSON.
- **Demonstrates:** Read-only, traceable evidence joining application audit data to a concrete synthetic FHIR R4 AuditEvent.
- **Supporting source/service:** `frontend/src/features/AuditorWorkspace.jsx`, `frontend/src/components/FhirJsonViewer.jsx`, `AuditService.java`, `AuditEventResponse.java`, and `FhirService.java`.
- **Known limitation:** Only the beginning of the JSON is visible in the fixed-height frame, and visual hash strings alone cannot independently prove chain integrity without the verification service/test result.

## Screenshot 16 — Readiness with transparent denominators

- **File / dimensions:** `16-system-readiness-with-denominators.png` — 3200 × 2000.
- **Description:** Auditor readiness page showing role-scoped numerators, denominators, percentages, blocked-access count, and separate generated versus validator-accepted FHIR type totals.
- **Demonstrates:** Evidence-based readiness without hiding denominator scope: 5/5 validation, 5/9 active consent, 5/5 provenance, 8/9 audit completeness, 1/1 integrity, and 11 generated plus 8 additional accepted types for 19 handled types.
- **Supporting source/service:** `frontend/src/features/ReadinessWorkspace.jsx`, `frontend/src/components/ReadinessCards.jsx`, `ReadinessResponse.java`, `ExchangeWorkflowService.readiness`, `FhirService.java`, and `GET /api/dashboard/readiness`.
- **Known limitation:** Metrics are point-in-time seeded evidence; the lower resource-type catalog extends below the viewport, and accepted-but-not-generated types are not demonstrated with one fixture each.

## Screenshot 17 — Mobile patient consent review

- **File / dimensions:** `17-patient-mobile-consent-review.png` — 1290 × 2796 (430 × 932 CSS pixels at 3×).
- **Description:** Responsive patient consent drawer showing the same pending requester, recipient, purpose, actions, and clinical categories at the required mobile width.
- **Demonstrates:** Readable single-column reflow with no horizontal page overflow and practical touch-sized close/navigation controls.
- **Supporting source/service:** `PatientWorkspace.jsx`, `ConsentTable.jsx`, `DetailDrawer.jsx`, `frontend/src/styles/layout.css`, `frontend/src/styles/components.css`, and the same consent API as Screenshot 03.
- **Known limitation:** The captured viewport covers the upper review content only; date details and decision buttons require vertical scrolling, and a still image cannot verify touch, focus, or screen-reader behavior.

## Screenshot 18 — Role-aware application modes

- **File / dimensions:** `18-role-modes-comparison.png` — 3200 × 2000.
- **Description:** Equal-scale side-by-side composite of the actual Facility user, Patient, and System auditor application shells.
- **Demonstrates:** One consistent product foundation with distinct navigation, hierarchy, task language, and allowed actions for each role.
- **Supporting source/service:** `frontend/src/features/RoleWorkspace.jsx`, `OverviewWorkspace.jsx`, `PatientWorkspace.jsx`, `AuditorWorkspace.jsx`, `AppShell.jsx`, and the deterministic composition in `frontend/e2e/validation-evidence.e2e.ts`.
- **Known limitation:** This is a presentation composite assembled from live captures, not a navigable application route; embedded interface text is intentionally small at whole-image scale.
