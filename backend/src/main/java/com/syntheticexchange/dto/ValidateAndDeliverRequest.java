package com.syntheticexchange.dto;

import com.fasterxml.jackson.databind.JsonNode;

public record ValidateAndDeliverRequest(
        Boolean useSynthetic,
        JsonNode bundle,
        String bundleJson
) {
}
