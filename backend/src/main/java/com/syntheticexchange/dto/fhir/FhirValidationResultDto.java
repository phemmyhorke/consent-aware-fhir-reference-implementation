package com.syntheticexchange.dto.fhir;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record FhirValidationResultDto(
        boolean valid,
        List<FhirIssueDto> issues,
        Set<String> resourceTypes
) {
    public FhirValidationResultDto {
        issues = issues == null ? List.of() : List.copyOf(issues);
        resourceTypes = resourceTypes == null
                ? Set.of()
                : Set.copyOf(new LinkedHashSet<>(resourceTypes));
    }
}
