package com.syntheticexchange.web.auth;

import com.syntheticexchange.domain.AuditOutcome;
import com.syntheticexchange.dto.fhir.AuditActorDto;
import com.syntheticexchange.security.JwtService;
import com.syntheticexchange.security.UserPrincipal;
import com.syntheticexchange.service.AuditService;
import com.syntheticexchange.web.CorrelationIdFilter;
import com.syntheticexchange.web.error.UnauthorizedApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping(path = "/api/auth", produces = MediaType.APPLICATION_JSON_VALUE)
public class AuthController {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditService auditService;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            AuditService auditService
    ) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    @PostMapping(path = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest
    ) {
        String normalizedEmail = request.email().strip().toLowerCase(Locale.ROOT);
        String correlationId = CorrelationIdFilter.get(servletRequest);

        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(normalizedEmail, request.password())
            );
            UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
            String token = jwtService.issueToken(principal);

            auditService.record(
                    correlationId,
                    "AUTHENTICATION_SUCCEEDED",
                    new AuditActorDto(principal.id(), principal.email(), principal.role().name(),
                            principal.organizationId()),
                    "Authentication",
                    principal.id(),
                    AuditOutcome.SUCCESS,
                    "Database-backed user authentication succeeded"
            );
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(new LoginResponse(token, AuthUserResponse.from(principal)));
        } catch (AuthenticationException exception) {
            auditService.record(
                    correlationId,
                    "AUTHENTICATION_FAILED",
                    AuditActorDto.system(null),
                    "Authentication",
                    "login",
                    AuditOutcome.DENIED,
                    "Authentication was denied"
            );
            throw new UnauthorizedApiException(
                    "INVALID_CREDENTIALS",
                    "The email or password is incorrect."
            );
        }
    }

    @GetMapping("/me")
    public AuthUserResponse me(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal == null) {
            throw new UnauthorizedApiException(
                    "AUTHENTICATION_REQUIRED",
                    "Authentication is required."
            );
        }
        return AuthUserResponse.from(principal);
    }

}
