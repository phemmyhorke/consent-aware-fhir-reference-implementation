package com.syntheticexchange.dto;

import com.fasterxml.jackson.databind.JsonNode;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;

public record TransferValidationResponse(
        TransferResponse transfer,
        FhirValidationResultDto validation,
        JsonNode bundle
) {
}
