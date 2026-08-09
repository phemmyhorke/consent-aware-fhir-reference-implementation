package com.syntheticexchange.dto.fhir;

public record AuditChainVerificationDto(
        boolean valid,
        long recordsChecked,
        Long firstInvalidSequence,
        String message
) {
}
