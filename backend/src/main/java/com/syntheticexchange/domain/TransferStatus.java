package com.syntheticexchange.domain;

public enum TransferStatus {
    REQUESTED,
    CONSENT_PENDING,
    APPROVED,
    DENIED,
    FHIR_VALIDATED,
    ENCRYPTED,
    DELIVERED,
    ACCESSED,
    EXPIRED,
    REVOKED
}
