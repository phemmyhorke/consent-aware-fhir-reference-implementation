package com.syntheticexchange.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.TransferStatus;

public record TransferAccessResponse(
        TransferResponse transfer,
        JsonNode bundle,
        ConsentStatus consentState,
        String packageIntegrity,
        String fhirValidationState,
        TransferStatus accessStatus
) {
}
