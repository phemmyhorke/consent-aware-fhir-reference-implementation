package com.syntheticexchange.dto;

import com.syntheticexchange.domain.ConsentAction;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.PurposeOfUse;

import java.time.Instant;
import java.util.List;

public record ConsentResponse(
        String id,
        String transferId,
        String patientId,
        String patientName,
        PatientResponse patient,
        String requesterOrganizationId,
        String requesterOrganizationName,
        String requestingOrganizationName,
        OrganizationResponse requesterOrganization,
        String recipientOrganizationId,
        String recipientOrganizationName,
        OrganizationResponse recipientOrganization,
        PurposeOfUse purpose,
        PurposeOfUse purposeOfUse,
        List<String> resourceTypes,
        List<ConsentAction> requestedActions,
        ConsentStatus status,
        Instant effectiveAt,
        Instant expiresAt,
        Instant dataPeriodStart,
        Instant dataPeriodEnd,
        Instant decisionAt,
        long version,
        Instant createdAt,
        Instant updatedAt
) {
    public ConsentResponse {
        resourceTypes = resourceTypes == null ? List.of() : List.copyOf(resourceTypes);
        requestedActions = requestedActions == null ? List.of() : List.copyOf(requestedActions);
    }
}
