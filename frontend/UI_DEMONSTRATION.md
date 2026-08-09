# UI Demonstration Guide

This application is a synthetic-data-only healthcare interoperability demonstration. Keep the visible **Synthetic Prototype — No Real Patient Data** boundary in every demo and never enter real patient information.

All seeded accounts use password `demo-password`.

## Role-aware demonstration sequence

### 1. Requesting facility

1. Sign in as `facility.a@synthetic.example`.
2. Confirm the facility-mode overview uses compact operational metrics and records.
3. Open **Transfer requests** and create a request for the seeded synthetic patient and Facility B.
4. On narrow screens, open **Filters** only when needed and confirm the disclosure reports the active-filter count.
5. Select a plain-language purpose and verify its exact HL7 v3 ActReason code:
   - Treatment — `TREAT`
   - Care coordination — `COC`
   - Patient request — `PATRQT`
   - Payment — `HPAYMT`
   - Healthcare operations — `HOPERAT`
6. Select only generated clinical categories: Patient, Encounter, Observation, and Condition. Accepted-only or planned generation types are not selectable.
7. Review recipient, purpose, disclose/access actions, clinical data period, consent effective date, and expiration before requesting consent.
8. Confirm only eligible approved requests expose **Validate & deliver**; blocked and completed rows do not present inert primary actions.

### 2. Synthetic patient

1. Sign out and sign in as `patient@synthetic.example`.
2. Open **Consent decisions** and select the pending request.
3. Confirm that the decision-first detail view clearly explains:
   - who is requesting and receiving the information;
   - why the information is requested and its exact purpose code;
   - disclose and access actions;
   - clinical/FHIR resource categories;
   - consent period and clinical `dataPeriod`;
   - what approval permits; and
   - what denial or later revocation blocks.
4. Approve through the confirmation dialog. Confirm the action disables while the decision is submitted.
5. For blocked-path demonstrations, use separate fresh requests for denial and approval-followed-by-revocation.
6. At mobile width, confirm the long review content scrolls independently while the decision actions remain available in the drawer footer.

### 3. Validation and delivery

1. Return as Facility A.
2. Open **FHIR validation** and confirm the delivery queue appears before the secondary technical validator.
3. Choose **Validate & deliver** for the approved request.
4. Open its detail drawer and FHIR tab only after reviewing the clinical/lifecycle summary.
5. Confirm the HAPI FHIR R4 result reports 0 errors and 0 warnings.
6. Review the protected-delivery evidence: AES-256-GCM payload protection, RSA-OAEP wrapping, signature, Bundle digest, recipient, and delivery state.

This demonstration validates FHIR R4. It does not claim US Core conformance or production terminology validation.

The zero-warning result applies to the generated exchange Bundle. Three non-blocking HAPI `Unknown element 'author'` messages can appear during backend startup while a third-party bundled validation resource is parsed; those startup messages are not Bundle validation warnings.

### 4. Receiving facility

1. Sign in as `facility.b@synthetic.example`.
2. Open **Received packages** and choose **Authorize & view** for the delivered package.
3. Confirm the application reports authenticated-recipient authorization, approved consent, verified integrity/signature/digest, valid FHIR, and accessed state.
4. Review the clinical-resource summary, then disclose raw FHIR JSON only if needed.
5. Confirm an access attempt after consent revocation is blocked with a plain-language explanation.

### 5. Read-only system auditor

1. Sign in as `auditor@synthetic.example`.
2. Confirm the shell is visibly read-only and mutation controls are absent.
3. Open **Audit records**, filter events, and review a transfer-correlated timeline.
4. Open event details and review actor, organization, outcome, purpose, consent reference, correlation ID, previous/current hashes, and FHIR AuditEvent JSON.
5. Open **System readiness** and confirm every percentage is paired with a numerator and denominator.
6. Confirm generated types, additional accepted validation types, and total validator-handled types are presented separately.

Backend authorization independently rejects auditor mutations; hidden controls are not the authorization mechanism.

## Blocked-path verification

The API verifier exercises the successful workflow and the denied, expired, revoked, wrong-organization, unauthenticated, invalid-FHIR, and auditor-mutation paths:

```bash
./scripts/verify-live-workflows.sh
```

The final run passed four role logins, five purpose transfers, and 128 assertions.

## Deterministic 19-screenshot validation

List the suite:

```bash
./scripts/capture-validation-evidence.sh --list
```

After integration is confirmed, create the validation screenshots in a fresh isolated Compose environment:

```bash
VALIDATION_CAPTURE_CONFIRMED=1 ./scripts/capture-validation-evidence.sh
```

Verify an existing set:

```bash
./scripts/capture-validation-evidence.sh --verify
```

The verified output is exactly 19 lossless PNG files in `artifacts/validation-evidence/hd/`, plus `SCREENSHOT_MANIFEST.json` and `axe-results.json`. Desktop states use 1600×1000 CSS pixels at 2×; the mobile patient review uses 430×932 at 3×. The role-mode comparison keeps facility, patient, and auditor screens uncropped and at equal scale.

Validation capture result: one Playwright scenario passed and all 19 files passed manifest validation.  
Automated axe result: 11 scans completed with zero critical or serious blocking violations and zero total recorded violations.

## Accessibility and responsive review

Verify at 390/430 px, 768 px, and 1440/1600 px widths:

- the synthetic-data banner remains visible;
- there is no document-level horizontal overflow;
- navigation becomes a controlled drawer on narrow screens;
- tables reflow into labelled records where specified;
- dialogs and drawers trap focus, close with Escape, and restore focus;
- actions, filters, tabs, disclosures, and menus operate by keyboard;
- focus indicators remain visible and targets remain practical;
- status is conveyed by text/icon as well as color;
- at 200% and 400% zoom, task content remains readable and operable; and
- reduced-motion mode suppresses non-essential animation.

The Playwright pipeline ran axe against 11 representative states with zero critical or serious blocking violations. Automated axe checks cannot establish WCAG 2.2 AA conformance. They do not replace manual keyboard review, zoom/reflow testing, screen-reader testing across platforms, high-contrast testing, cognitive review, or task testing with patients and healthcare staff.

See `../UI_POLISH_AUDIT.md` for the final journey audit, `../UI_REDESIGN_REPORT.md` for the design record, and `../TEST_REPORT.md` for current test/runtime results.
