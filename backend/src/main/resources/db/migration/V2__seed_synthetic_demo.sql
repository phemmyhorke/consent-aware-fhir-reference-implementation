INSERT INTO organizations (id, name, fhir_identifier, active, created_at)
VALUES
    ('org-a', 'Synthetic General Hospital A', 'urn:synthetic:organization:a', TRUE, CURRENT_TIMESTAMP),
    ('org-b', 'Synthetic Specialty Hospital B', 'urn:synthetic:organization:b', TRUE, CURRENT_TIMESTAMP);

INSERT INTO patients (
    id,
    fhir_patient_id,
    display_name,
    date_of_birth,
    managing_organization_id,
    synthetic,
    created_at
)
VALUES (
    'patient-synthetic-001',
    'synthetic-patient-001',
    'Alex Morgan (Synthetic)',
    DATE '1988-04-12',
    'org-a',
    TRUE,
    CURRENT_TIMESTAMP
);

-- All three demonstration accounts use the password "demo-password".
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
VALUES
    (
        'user-facility-a',
        'facility.a@synthetic.example',
        '$2y$12$RenvpfvcNolRipBTcNNRUOrQhiejWbQkkJaMsqgxLG087rw5s9Ozm',
        'Facility A Clinician',
        'FACILITY_USER',
        'org-a',
        NULL,
        TRUE,
        CURRENT_TIMESTAMP
    ),
    (
        'user-patient',
        'patient@synthetic.example',
        '$2y$12$RenvpfvcNolRipBTcNNRUOrQhiejWbQkkJaMsqgxLG087rw5s9Ozm',
        'Alex Morgan (Synthetic)',
        'PATIENT',
        NULL,
        'patient-synthetic-001',
        TRUE,
        CURRENT_TIMESTAMP
    ),
    (
        'user-facility-b',
        'facility.b@synthetic.example',
        '$2y$12$RenvpfvcNolRipBTcNNRUOrQhiejWbQkkJaMsqgxLG087rw5s9Ozm',
        'Facility B Clinician',
        'FACILITY_USER',
        'org-b',
        NULL,
        TRUE,
        CURRENT_TIMESTAMP
    );

INSERT INTO consents (
    id,
    patient_id,
    requester_organization_id,
    recipient_organization_id,
    purpose,
    resource_types,
    status,
    effective_at,
    expires_at,
    decision_at,
    version,
    created_at,
    updated_at
)
VALUES (
    'consent-demo-001',
    'patient-synthetic-001',
    'org-a',
    'org-b',
    'TREATMENT',
    'Patient,Encounter,Observation,Consent,Provenance',
    'PENDING',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP + INTERVAL '7' DAY,
    NULL,
    0,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
);

INSERT INTO transfers (
    id,
    consent_id,
    patient_id,
    sender_organization_id,
    recipient_organization_id,
    purpose,
    resource_types,
    status,
    correlation_id,
    expires_at,
    version,
    created_at,
    updated_at
)
VALUES (
    'transfer-demo-001',
    'consent-demo-001',
    'patient-synthetic-001',
    'org-a',
    'org-b',
    'TREATMENT',
    'Patient,Encounter,Observation,Consent,Provenance',
    'CONSENT_PENDING',
    'demo-correlation-001',
    CURRENT_TIMESTAMP + INTERVAL '7' DAY,
    0,
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP
);
