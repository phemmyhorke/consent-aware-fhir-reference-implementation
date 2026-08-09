package com.syntheticexchange.service;

import com.syntheticexchange.dto.fhir.FhirIssueDto;

import java.util.List;

public class FhirValidationException extends RuntimeException {
    private final List<FhirIssueDto> issues;

    public FhirValidationException(String message, List<FhirIssueDto> issues) {
        super(message);
        this.issues = issues == null ? List.of() : List.copyOf(issues);
    }

    public List<FhirIssueDto> getIssues() {
        return issues;
    }
}
