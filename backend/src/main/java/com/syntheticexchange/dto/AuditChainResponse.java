package com.syntheticexchange.dto;

import java.util.List;

public record AuditChainResponse(
        boolean valid,
        boolean chainValid,
        long recordsChecked,
        Long firstInvalidSequence,
        String message,
        List<AuditEventResponse> events
) {
    public AuditChainResponse {
        events = events == null ? List.of() : List.copyOf(events);
    }
}
