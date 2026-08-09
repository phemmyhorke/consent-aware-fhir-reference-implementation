package com.syntheticexchange.dto.fhir;

import com.syntheticexchange.domain.AuditOutcome;

import java.time.Instant;

public record AuditRecordDto(
        Long sequence,
        String correlationId,
        String eventType,
        AuditActorDto actor,
        String targetType,
        String targetId,
        AuditOutcome outcome,
        String detail,
        String fhirAuditEventJson,
        String previousHash,
        String recordHash,
        Instant createdAt
) {
}
