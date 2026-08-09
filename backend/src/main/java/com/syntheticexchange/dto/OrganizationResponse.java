package com.syntheticexchange.dto;

import java.time.Instant;

public record OrganizationResponse(
        String id,
        String name,
        String displayName,
        String fhirIdentifier,
        boolean active,
        Instant createdAt
) {
}
