# Reproduced Validation Execution Summary

- Release: **1.0.0**
- Tested source commit: **`71f2d9afc083ea5c0d9dad98179ed4cf8e06369f`**
- Execution date: **August 9, 2026**
- Execution context: **Local Mac, outside the Codex sandbox**

The complete v1.0.0 validation was reproduced successfully against the exact source commit above.

## Evidence timestamps

| Event | Timestamp |
| --- | --- |
| Playwright execution started | `2026-08-09T19:56:12.425Z` |
| Fresh axe evidence generated | `2026-08-09T19:56:39.262Z` |
| Validation capture timestamp | `2026-08-09T19:56:39.338Z` |

The supplied results establish August 9, 2026, as the date of the complete validation run. Exact start and completion timestamps were retained only for the Playwright evidence-capture portion.

## Environment

| Component | Reproduced environment |
| --- | --- |
| Java | 21.0.12 LTS |
| Maven | 3.9.9 |
| Node.js | 22.23.2 |
| npm | 10.9.8 |
| Docker | Available |
| Docker Compose | Available |
| jq | Available |

## Results

| Gate | Reproduced result |
| --- | --- |
| Backend clean test suite | BUILD SUCCESS; 58 tests; 0 failures, 0 errors, 0 skipped |
| Backend executable package | BUILD SUCCESS; executable Spring Boot JAR produced |
| Frontend `npm ci` | Success |
| Frontend lint | Success |
| Frontend Vitest | 24 files passed; 57 tests passed |
| Frontend production build | Success |
| Playwright validation | 1 scenario passed; 0 skipped, unexpected, or flaky |
| Screenshot evidence | Exactly 19 lossless PNGs regenerated; filenames, dimensions, byte sizes, and SHA-256 values verified |
| Automated axe evidence | 11 fresh scans; 0 recorded violations and 0 critical/serious blocking violations |
| Live workflow verifier | PASS; 4 role logins, 5 fresh purpose transfers, 128 assertions |

The live verifier covered successful exchange, denied consent, revoked consent, expired consent, wrong-organization blocking, invalid-FHIR behavior, and read-only auditor behavior.

## Evidence curation

- `SCREENSHOT_MANIFEST.json`, `axe-results.json`, and the 19 PNGs are preserved as generated.
- `.capture-metadata.json` is an internal manifest-generation input whose useful fields are present in `SCREENSHOT_MANIFEST.json`.
- `playwright-report.json` and `playwright-results/` are mutable raw Playwright reporter/runner output and are excluded from the public release. The reproduced aggregate result is retained in this summary.

## Limitations

- The validation uses synthetic data only. The prototype is not for clinical use, and no production deployment is claimed.
- HAPI FHIR R4 validation is not US Core certification.
- Automated axe testing is not full WCAG certification and does not replace manual accessibility evaluation.
- Prototype cryptographic controls are not independently certified for production use.
- Modified-package rejection was not intentionally exercised by altering the live database; the existing backend integration tests cover that rejection path.
