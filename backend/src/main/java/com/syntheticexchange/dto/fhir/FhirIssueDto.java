package com.syntheticexchange.dto.fhir;

public record FhirIssueDto(
        String severity,
        String code,
        String location,
        String message
) {
}
