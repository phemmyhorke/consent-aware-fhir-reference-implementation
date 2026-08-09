package com.syntheticexchange.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConsentDecisionRequest(
        @NotBlank @Size(max = 16) String decision
) {
}
