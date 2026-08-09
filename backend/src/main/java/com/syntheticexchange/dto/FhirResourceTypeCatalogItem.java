package com.syntheticexchange.dto;

public record FhirResourceTypeCatalogItem(
        String resourceType,
        String label,
        String description,
        boolean selectable,
        String status
) {
}
