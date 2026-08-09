package com.syntheticexchange.dto;

import java.time.Instant;
import java.time.LocalDate;

public record PatientResponse(
        String id,
        String fhirPatientId,
        String displayName,
        LocalDate dateOfBirth,
        String managingOrganizationId,
        String managingOrganizationName,
        OrganizationResponse managingOrganization,
        boolean synthetic,
        Instant createdAt
) {
}
