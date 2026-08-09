ALTER TABLE consents
    ADD COLUMN data_period_start TIMESTAMP WITH TIME ZONE;

ALTER TABLE consents
    ADD COLUMN data_period_end TIMESTAMP WITH TIME ZONE;

UPDATE consents
SET data_period_start = effective_at - INTERVAL '365' DAY,
    data_period_end = effective_at;

-- Practitioner and PractitionerRole are generated exchange evidence for every package.
UPDATE consents
SET resource_types = resource_types || ',Practitioner,PractitionerRole';

UPDATE transfers
SET resource_types = resource_types || ',Practitioner,PractitionerRole';

ALTER TABLE consents
    ALTER COLUMN data_period_start SET NOT NULL;

ALTER TABLE consents
    ALTER COLUMN data_period_end SET NOT NULL;

ALTER TABLE consents
    ADD CONSTRAINT ck_consents_data_period
        CHECK (data_period_end > data_period_start);

ALTER TABLE consents
    ADD CONSTRAINT ck_consents_purpose
        CHECK (purpose IN (
            'TREATMENT',
            'CARE_COORDINATION',
            'PATIENT_REQUEST',
            'PAYMENT',
            'HEALTHCARE_OPERATIONS'
        ));

ALTER TABLE transfers
    ADD CONSTRAINT ck_transfers_purpose
        CHECK (purpose IN (
            'TREATMENT',
            'CARE_COORDINATION',
            'PATIENT_REQUEST',
            'PAYMENT',
            'HEALTHCARE_OPERATIONS'
        ));

ALTER TABLE app_users DROP CONSTRAINT ck_app_users_role;
ALTER TABLE app_users DROP CONSTRAINT ck_app_users_principal_scope;

ALTER TABLE app_users
    ADD CONSTRAINT ck_app_users_role
        CHECK (role IN ('FACILITY_USER', 'PATIENT', 'SYSTEM_AUDITOR'));

ALTER TABLE app_users
    ADD CONSTRAINT ck_app_users_principal_scope CHECK (
        (role = 'FACILITY_USER' AND organization_id IS NOT NULL AND patient_id IS NULL)
        OR (role = 'PATIENT' AND patient_id IS NOT NULL AND organization_id IS NULL)
        OR (role = 'SYSTEM_AUDITOR' AND organization_id IS NULL AND patient_id IS NULL)
    );

-- Synthetic demonstration account; password is "demo-password", matching the other demo identities.
INSERT INTO app_users (
    id,
    email,
    password_hash,
    display_name,
    role,
    organization_id,
    patient_id,
    enabled,
    created_at
)
VALUES (
    'user-system-auditor',
    'auditor@synthetic.example',
    '$2y$12$RenvpfvcNolRipBTcNNRUOrQhiejWbQkkJaMsqgxLG087rw5s9Ozm',
    'Synthetic Exchange Auditor',
    'SYSTEM_AUDITOR',
    NULL,
    NULL,
    TRUE,
    CURRENT_TIMESTAMP
);
