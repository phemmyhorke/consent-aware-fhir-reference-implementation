package com.syntheticexchange.dto;

import com.syntheticexchange.domain.AuditOutcome;
import com.syntheticexchange.domain.PurposeOfUse;

import java.time.Instant;

public record AuditEventResponse(
        Long id,
        Long sequence,
        String correlationId,
        String eventType,
        String actor,
        String actorEmail,
        String actorRole,
        String actorOrganizationId,
        String targetType,
        String targetId,
        AuditOutcome outcome,
        String description,
        String detail,
        String fhirAuditEventJson,
        String previousHash,
        String recordHash,
        Instant recordedAt,
        Instant timestamp,
        Instant createdAt,
        PurposeOfUse purpose,
        String purposeCode,
        String purposeLabel,
        String consentReference
) {
}
