package com.syntheticexchange.dto.fhir;

public record AuditActorDto(
        String userId,
        String email,
        String role,
        String organizationId
) {
    public static AuditActorDto system(String organizationId) {
        return new AuditActorDto("system", "system@synthetic.example", "SYSTEM", organizationId);
    }
}
