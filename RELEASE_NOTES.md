# Release Notes — Version 1.0.0

Prepared: August 2026  
Maintainer: Femi Oke  
Canonical archive: `Consent-Aware-FHIR-Exchange-Prototype-v1.0.0-Public-Release.zip`

This release provides the public source distribution of the Consent-Aware FHIR Exchange Prototype.

## Included

- Consent-gated synthetic FHIR R4 exchange workflow
- Facility, patient, recipient, and read-only auditor interfaces
- Organization-aware backend authorization
- Consent, DocumentReference, Provenance, and AuditEvent records
- Protected package, digest, signature, and integrity checks
- Backend and frontend automated tests
- Live synthetic workflow verifier
- 19 regenerated and verified lossless validation screenshots with a machine-verifiable manifest
- 11 fresh automated axe scan records
- Curated reproduced-execution summary
- Apache License 2.0
- 2024 academic-origin documentation and a privacy-redacted CS 599 project proposal
- Project-design, authorship, and AI-assisted-development documentation
- Complete source inventory in `SOURCE_MANIFEST.json`

## Reproduced validation

Complete validation was reproduced successfully on August 9, 2026, against source commit `71f2d9afc083ea5c0d9dad98179ed4cf8e06369f`. The backend passed 58 tests with no failures, errors, or skips and produced its executable package. Frontend dependency installation, lint, 57 tests in 24 Vitest files, and production build succeeded. One Playwright scenario regenerated and verified 19 screenshots with fresh axe evidence. The live verifier returned PASS with 4 role logins, 5 fresh purpose transfers, and 128 assertions. Curated evidence is under `artifacts/validation-evidence/`; mutable raw Playwright reporter and runner output is excluded from the public release.

## Project record

The academic progression and evidence boundary are documented in `ACADEMIC_ORIGIN.md`. Public-repository, privacy, and versioning boundaries are documented in `PROJECT_PROVENANCE.md`. Project design, implementation direction, validation responsibility, and AI-assisted development are documented in `PROJECT_DESIGN_AND_AUTHORSHIP.md` and `AI_ASSISTED_DEVELOPMENT.md`. `DOCUMENTATION_INDEX.md` links the complete release record.

## Limitations

Synthetic data only. Not for clinical use. No production deployment, clinical validation, organizational adoption, regulatory approval, medical-device status, US Core certification, complete WCAG certification, or production cryptographic certification is claimed.
