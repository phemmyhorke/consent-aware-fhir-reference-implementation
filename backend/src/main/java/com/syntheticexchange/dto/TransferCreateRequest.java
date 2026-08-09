package com.syntheticexchange.dto;

import com.syntheticexchange.domain.PurposeOfUse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public record TransferCreateRequest(
        @NotBlank @Size(max = 64) String patientId,
        @NotBlank @Size(max = 64) String recipientOrganizationId,
        PurposeOfUse purpose,
        PurposeOfUse purposeOfUse,
        @Size(max = 32) List<@NotBlank @Size(max = 80) String> resourceTypes,
        @Size(max = 32) List<@NotBlank @Size(max = 80) String> requestedResourceTypes,
        Instant effectiveAt,
        Instant expiresAt,
        Instant dataPeriodStart,
        Instant dataPeriodEnd,
        Boolean useSynthetic
) {
}
