package com.syntheticexchange.dto;

import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.domain.TransferStatus;

import java.time.Instant;
import java.util.List;

public record TransferResponse(
        String id,
        String consentId,
        String patientId,
        String patientName,
        PatientResponse patient,
        String senderOrganizationId,
        String senderOrganizationName,
        OrganizationResponse senderOrganization,
        String recipientOrganizationId,
        String recipientOrganizationName,
        OrganizationResponse recipientOrganization,
        PurposeOfUse purpose,
        PurposeOfUse purposeOfUse,
        List<String> resourceTypes,
        TransferStatus status,
        String bundleHash,
        String correlationId,
        Instant expiresAt,
        Instant deliveredAt,
        Instant accessedAt,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
    public TransferResponse {
        resourceTypes = resourceTypes == null ? List.of() : List.copyOf(resourceTypes);
    }
}
