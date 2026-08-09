CREATE TABLE organizations (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(160) NOT NULL UNIQUE,
    fhir_identifier VARCHAR(160) NOT NULL UNIQUE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE patients (
    id VARCHAR(64) PRIMARY KEY,
    fhir_patient_id VARCHAR(128) NOT NULL UNIQUE,
    display_name VARCHAR(160) NOT NULL,
    date_of_birth DATE NOT NULL,
    managing_organization_id VARCHAR(64) NOT NULL,
    synthetic BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_patients_managing_organization
        FOREIGN KEY (managing_organization_id) REFERENCES organizations (id),
    CONSTRAINT ck_patients_synthetic_only CHECK (synthetic = TRUE)
);

CREATE TABLE app_users (
    id VARCHAR(64) PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(120) NOT NULL,
    display_name VARCHAR(160) NOT NULL,
    role VARCHAR(32) NOT NULL,
    organization_id VARCHAR(64),
    patient_id VARCHAR(64),
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_app_users_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_app_users_patient
        FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT ck_app_users_role CHECK (role IN ('FACILITY_USER', 'PATIENT')),
    CONSTRAINT ck_app_users_principal_scope CHECK (
        (role = 'FACILITY_USER' AND organization_id IS NOT NULL AND patient_id IS NULL)
        OR (role = 'PATIENT' AND patient_id IS NOT NULL AND organization_id IS NULL)
    )
);

CREATE TABLE consents (
    id VARCHAR(64) PRIMARY KEY,
    patient_id VARCHAR(64) NOT NULL,
    requester_organization_id VARCHAR(64) NOT NULL,
    recipient_organization_id VARCHAR(64) NOT NULL,
    purpose VARCHAR(128) NOT NULL,
    resource_types VARCHAR(512) NOT NULL,
    status VARCHAR(32) NOT NULL,
    effective_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    decision_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_consents_patient
        FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT fk_consents_requester
        FOREIGN KEY (requester_organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_consents_recipient
        FOREIGN KEY (recipient_organization_id) REFERENCES organizations (id),
    CONSTRAINT ck_consents_status CHECK (
        status IN ('PENDING', 'APPROVED', 'DENIED', 'REVOKED', 'EXPIRED')
    ),
    CONSTRAINT ck_consents_distinct_organizations CHECK (
        requester_organization_id <> recipient_organization_id
    ),
    CONSTRAINT ck_consents_valid_window CHECK (expires_at > effective_at)
);

CREATE TABLE transfers (
    id VARCHAR(64) PRIMARY KEY,
    consent_id VARCHAR(64) NOT NULL,
    patient_id VARCHAR(64) NOT NULL,
    sender_organization_id VARCHAR(64) NOT NULL,
    recipient_organization_id VARCHAR(64) NOT NULL,
    purpose VARCHAR(128) NOT NULL,
    resource_types VARCHAR(512) NOT NULL,
    status VARCHAR(32) NOT NULL,
    bundle_hash VARCHAR(128),
    ciphertext TEXT,
    payload_iv VARCHAR(64),
    wrapped_key TEXT,
    signature TEXT,
    sender_key_id VARCHAR(64),
    recipient_key_id VARCHAR(64),
    correlation_id VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    delivered_at TIMESTAMP WITH TIME ZONE,
    accessed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_transfers_consent
        FOREIGN KEY (consent_id) REFERENCES consents (id),
    CONSTRAINT fk_transfers_patient
        FOREIGN KEY (patient_id) REFERENCES patients (id),
    CONSTRAINT fk_transfers_sender
        FOREIGN KEY (sender_organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_transfers_recipient
        FOREIGN KEY (recipient_organization_id) REFERENCES organizations (id),
    CONSTRAINT ck_transfers_status CHECK (
        status IN (
            'REQUESTED', 'CONSENT_PENDING', 'APPROVED', 'DENIED',
            'FHIR_VALIDATED', 'ENCRYPTED', 'DELIVERED', 'ACCESSED',
            'EXPIRED', 'REVOKED'
        )
    ),
    CONSTRAINT ck_transfers_distinct_organizations CHECK (
        sender_organization_id <> recipient_organization_id
    )
);

CREATE TABLE organization_keys (
    id VARCHAR(64) PRIMARY KEY,
    organization_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    public_key TEXT NOT NULL,
    encrypted_private_key TEXT NOT NULL,
    private_key_iv VARCHAR(64) NOT NULL,
    algorithm VARCHAR(64) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    rotated_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_organization_keys_organization
        FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT ck_organization_keys_status CHECK (status IN ('ACTIVE', 'RETIRED', 'REVOKED'))
);

CREATE TABLE audit_records (
    audit_sequence BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    correlation_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    actor_user_id VARCHAR(64),
    actor_email VARCHAR(254),
    actor_role VARCHAR(32),
    actor_organization_id VARCHAR(64),
    target_type VARCHAR(80) NOT NULL,
    target_id VARCHAR(128) NOT NULL,
    outcome VARCHAR(32) NOT NULL,
    detail TEXT,
    fhir_audit_event_json TEXT NOT NULL,
    previous_hash VARCHAR(128),
    record_hash VARCHAR(128) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_audit_records_outcome CHECK (
        outcome IN ('SUCCESS', 'DENIED', 'FAILURE', 'TAMPERED')
    )
);

CREATE INDEX ix_patients_managing_organization
    ON patients (managing_organization_id);
CREATE INDEX ix_consents_patient_created
    ON consents (patient_id, created_at);
CREATE INDEX ix_consents_requester_created
    ON consents (requester_organization_id, created_at);
CREATE INDEX ix_consents_recipient_created
    ON consents (recipient_organization_id, created_at);
CREATE INDEX ix_transfers_patient_created
    ON transfers (patient_id, created_at);
CREATE INDEX ix_transfers_sender_created
    ON transfers (sender_organization_id, created_at);
CREATE INDEX ix_transfers_recipient_created
    ON transfers (recipient_organization_id, created_at);
CREATE INDEX ix_organization_keys_lookup
    ON organization_keys (organization_id, status, created_at);
CREATE INDEX ix_audit_records_correlation
    ON audit_records (correlation_id, audit_sequence);
CREATE INDEX ix_audit_records_target
    ON audit_records (target_type, target_id, audit_sequence);
