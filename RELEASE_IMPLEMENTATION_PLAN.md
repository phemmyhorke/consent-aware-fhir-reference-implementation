# Release Implementation Plan

Release: **1.0.0**  
Prepared: **August 2026**  
Maintainer: **Femi Oke**  
Scope: authoritative Spring Boot backend, React frontend, synthetic PostgreSQL data, validation records, and source documentation

## Release objectives

1. Publish a technically inspectable synthetic reference implementation.
2. Preserve explicit non-clinical-use and non-certification boundaries.
3. Provide repeatable build, test, workflow, screenshot, and packaging commands.
4. Publish clear academic-continuity, project-provenance, project-design, authorship, and AI-assisted-development records.
5. Exclude credentials, local environments, dependencies, build output, database state, logs, and nested archives.

## Release contents

- Java 21 / Spring Boot 3.5.3 backend
- HAPI FHIR R4 8.10.0 processing
- PostgreSQL 16 / Flyway V1–V4 persistence
- React 18 / Vite frontend
- Backend and frontend automated tests
- Repeatable live-workflow verifier
- 19 lossless validation screenshots and screenshot manifest
- 11 automated axe scan records
- Apache License 2.0 and project notice
- Academic-origin, project-provenance, project-design, authorship, and AI-assisted-development documentation

## Readiness checks

| Check | Status |
| --- | --- |
| Synthetic-data warning is visible | Complete |
| Environment-backed secrets and configuration | Complete |
| Consent and authorization paths | Complete |
| FHIR R4 generation and validation | Complete |
| Successful and blocked workflow verification | Complete |
| Role-aware interface and responsive behavior | Complete |
| Screenshot manifest and file hashes | Complete |
| Automated axe records | Complete |
| Source allowlist and archive validation | Complete |
| License, notice, academic continuity, project provenance, project responsibility, and AI-assisted-development records | Complete |

## Release commands

Verify the packaged screenshots:

```bash
./scripts/capture-validation-evidence.sh --verify
```

Create the source archive:

```bash
./scripts/create-release.sh
```

The default archive name is `consent-aware-fhir-exchange-prototype-v1.0.0.tgz`.

## Release boundaries

- No real patient data.
- No claim of production deployment or organizational adoption.
- No claim of clinical validation, regulatory approval, or medical-device status.
- No claim of US Core conformance.
- No claim that automated accessibility scans establish complete WCAG conformance.
