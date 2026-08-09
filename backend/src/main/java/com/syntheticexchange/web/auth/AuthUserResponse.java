package com.syntheticexchange.web.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.syntheticexchange.domain.UserRole;
import com.syntheticexchange.security.UserPrincipal;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record AuthUserResponse(
        String id,
        String email,
        String displayName,
        UserRole role,
        String organizationId,
        String organizationName,
        String patientId
) {
    public static AuthUserResponse from(UserPrincipal principal) {
        return new AuthUserResponse(
                principal.id(),
                principal.email(),
                principal.displayName(),
                principal.role(),
                principal.organizationId(),
                principal.organizationName(),
                principal.patientId()
        );
    }
}
