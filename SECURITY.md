# Security and Safe-Use Policy

## Scope

Consent-Aware FHIR Exchange Prototype is an executable healthcare-interoperability demonstration. The repository is intended for local development and testing with the synthetic records supplied by its migrations. It is not approved for real patient information, production clinical decisions, or an internet-accessible deployment.

This document describes controls present in the current implementation and the conditions for using the demo safely. It is not a certification, compliance attestation, threat model, or independent assessment.

## Supported use

Only the current repository state is supported, and only as a synthetic-data demonstration. Do not enter, import, upload, transmit, or derive real protected health information (PHI), personally identifiable information (PII), credentials from another system, or production cryptographic material.

The values in `.env.example`, including the demonstration database password, JWT secret, master key, user accounts, and `demo-password`, are intentionally public. They are suitable only for an isolated local demonstration and must never be reused in a shared environment.

## Implemented controls

### Authentication and authorization

- Spring Security protects application endpoints except login, health, and API-documentation routes.
- Passwords are stored as BCrypt hashes. Successful and failed login attempts produce audit records without recording the submitted password.
- JWTs are signed, issuer-checked, time-limited bearer tokens. A token contains the database user ID as its subject; role, enabled state, organization, and patient assignment are reloaded from PostgreSQL on every authenticated request.
- Facility and patient authorization uses the authenticated principal. Browser-supplied user or sender-organization fields are not used to establish identity.
- Patient, sender-organization, recipient-organization, transfer, and consent relationships are checked before protected workflow operations.
- CORS uses an environment-configured allowlist and does not allow credentialed cross-origin requests.
- Authentication and authorization failures return structured responses without stack traces or persistence details. Correlation IDs support server-side tracing.

The backend is stateless and uses bearer tokens rather than cookie authentication, so CSRF protection is disabled in the Spring Security configuration. Introducing cookie-based authentication would require a new CSRF design.

### Consent enforcement

Consent is enforced before FHIR generation, delivery, and recipient access. The implementation checks:

- patient ownership;
- requesting and receiving organizations;
- purpose of use;
- permitted FHIR resource types;
- effective and expiration times; and
- current status, including pending, approved, denied, expired, and revoked.

Denied, expired, and revoked consent blocks the workflow. Expiration and revocation are reflected in persisted transfer state. Consent and Provenance resources accompany generated transfer Bundles.

### FHIR validation and transfer protection

- HAPI FHIR R4 parses and validates Bundles and enforces the transfer's approved resource-type scope.
- Synthetic Bundle generation is restricted to patients marked as synthetic in the database.
- Each protected transfer uses a random AES-256 key with AES-GCM authenticated encryption and a random IV.
- The transfer key is wrapped for the recipient with RSA-OAEP using SHA-256 and MGF1-SHA-256.
- The sender signs canonical package metadata and encrypted content with SHA-256 with RSA. The recipient verifies this signature before unwrapping or decrypting the package.
- Authenticated additional data binds ciphertext to the transfer ID, correlation ID, sender, and recipient. A SHA-256 plaintext digest is also checked after decryption.
- Organization RSA private keys are encrypted in PostgreSQL with AES-GCM under `APP_MASTER_KEY`; the public key is stored separately. Service-layer key retirement and revocation checks are implemented.

These controls protect the application envelope. They do not add TLS to the local Docker network or host ports and do not provide database transparent-data encryption.

### Auditability

- Authentication, consent, authorization, validation, encryption, delivery, decryption, access, and failure events are recorded as FHIR R4 AuditEvent JSON plus normalized audit metadata.
- Audit details are length-limited and redact common credential, token, key, ciphertext, and signature patterns. Clinical FHIR payloads are not written into audit details.
- Audit records form a SHA-256 hash chain and can be verified for content or linkage changes.

The hash chain is tamper-evident, not immutable storage. A database administrator could delete, truncate, replace, or roll back the chain. A production system would need protected external log export, retention controls, monitoring, and independent time anchoring as appropriate.

### Runtime safeguards

- PostgreSQL schema changes and synthetic seed data are applied through versioned Flyway migrations; Hibernate validates rather than creates the production schema.
- The backend container runs as an unprivileged application user.
- The frontend proxy sets a restrictive Content Security Policy and headers that disable framing, MIME sniffing, referrer leakage, camera, microphone, and geolocation access.
- Docker Compose waits for database and backend health checks before starting dependent services.
- Application secrets and connection settings are supplied through environment variables rather than source-code constants.

## Configuration and key handling

Before any use beyond a single-user local demo:

1. Create a local `.env` from `.env.example`; keep `.env` out of version control.
2. Replace every demonstration credential. `JWT_SECRET` must contain at least 32 bytes. `APP_MASTER_KEY` must be a Base64-encoded value that decodes to exactly 32 bytes.
3. Generate secrets with a cryptographically secure generator and store them in an operating-system or managed secret store. Do not put replacement secrets in source files, images, screenshots, logs, tickets, or chat transcripts.
4. Restrict `CORS_ALLOWED_ORIGINS` to the exact trusted frontend origin. Do not use wildcard origins.
5. Protect PostgreSQL and its backups. The database contains user hashes, encrypted transfer packages, encrypted organization private keys, consent state, and audit records.
6. Treat `APP_MASTER_KEY` as a root encryption secret. Losing it makes stored private keys unavailable; disclosure can expose every organization private key encrypted under it. Back it up and rotate it only with a tested re-encryption procedure. This repository does not implement master-key rewrapping.
7. Treat changing `JWT_SECRET` as token invalidation: previously issued tokens will no longer verify. The repository does not implement a JWT revocation list or refresh-token service.

The internal organization-key rotation routine retires the previous key and creates a new active key, while explicit revocation prevents use of a revoked key. No administrator-facing, audited key-management control plane is included; production key lifecycle operations should be implemented through an external KMS or HSM and controlled operating procedures.

## Safe local operation

- Use only the supplied synthetic patient and demonstration accounts.
- Run the application on a trusted workstation. Docker Compose publishes frontend, backend, and PostgreSQL ports and does not configure TLS; use host firewall rules and avoid exposing those ports to an untrusted network.
- Do not use the demonstration environment as a gateway to an EHR, health information exchange, identity provider, production FHIR endpoint, or clinical database.
- Swagger/OpenAPI and health endpoints are intentionally reachable without authentication for local development. Restrict or disable them before any shared deployment.
- Do not paste access tokens or full application responses into public bug reports. Clear browser session storage and remove local containers and volumes when a demonstration environment is no longer needed.

## Reporting a vulnerability

Report suspected vulnerabilities privately to the repository owner or through the hosting platform's private vulnerability-reporting feature. Do not open a public issue containing exploit details, credentials, tokens, private keys, database contents, or sensitive logs before the maintainer has had an opportunity to review the report.

A useful report includes:

- the affected commit or application version;
- the relevant component and endpoint;
- impact and preconditions;
- minimal reproduction steps using only synthetic data;
- expected and observed behavior; and
- a proposed mitigation, if known.

Do not test against systems or accounts you do not own or have explicit permission to assess. Do not use real patient data in a reproduction. If a credential or key may have been disclosed, stop sharing the material, rotate it through the owning environment, preserve non-sensitive correlation IDs and timestamps, and notify the maintainer privately.

## Production and compliance limitations

This demo has not been established as compliant with HIPAA, HITECH, 42 CFR Part 2, GDPR, SOC 2, HITRUST, or any payer, provider, regional, or national interoperability program. It does not provide a Business Associate Agreement, clinical safety case, records-retention policy, or legal basis for processing real patient data.

### Consent-scope limitations

- Bounded patient-directed consent is implemented for adult, self-directed
  synthetic scenarios only.
- Minors, delegated or surrogate consent, and guardianship arrangements are
  not implemented.
- Emergency or break-glass override is not implemented.
- Jurisdiction-specific consent adjudication is not implemented; no
  state-law or cross-jurisdiction rule engine is present.
- Comprehensive sensitivity segmentation, including behavioral health,
  substance use, HIV status, and reproductive-care categories, is not
  implemented.

Production adoption would require, at minimum, environment-specific architecture and legal review plus controls not present here, including:

- TLS for every external and service-to-service connection;
- managed identity, MFA, and an appropriate OAuth/OIDC or SMART on FHIR authorization design;
- login throttling, abuse protection, account recovery, token revocation, and session governance;
- KMS/HSM-backed key custody, separation of duties, rotation automation, and recovery testing;
- network segmentation, database encryption and access controls, encrypted backups, restore testing, and disaster recovery;
- centralized security monitoring, protected audit export, alerting, retention, and incident response;
- production terminology services, conformance profiles, validation policy, and clinical governance;
- deployment hardening, dependency and patch management, operational monitoring, capacity planning, and change control; and
- privacy review, data minimization, patient-rights workflows, retention/deletion rules, vendor review, and applicable contracts.

Passing the included automated tests demonstrates the documented synthetic workflow. It does not establish production fitness, clinical correctness, or regulatory compliance.
