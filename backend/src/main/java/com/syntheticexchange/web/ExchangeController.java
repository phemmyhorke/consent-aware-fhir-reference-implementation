package com.syntheticexchange.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.syntheticexchange.dto.AuditChainResponse;
import com.syntheticexchange.dto.AuditEventResponse;
import com.syntheticexchange.dto.ConsentDecisionRequest;
import com.syntheticexchange.dto.ConsentResponse;
import com.syntheticexchange.dto.FhirResourceTypeCatalogItem;
import com.syntheticexchange.dto.OrganizationResponse;
import com.syntheticexchange.dto.PatientResponse;
import com.syntheticexchange.dto.ReadinessResponse;
import com.syntheticexchange.dto.TransferAccessResponse;
import com.syntheticexchange.dto.TransferCreateRequest;
import com.syntheticexchange.dto.TransferResponse;
import com.syntheticexchange.dto.TransferValidationResponse;
import com.syntheticexchange.dto.ValidateAndDeliverRequest;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;
import com.syntheticexchange.security.UserPrincipal;
import com.syntheticexchange.service.ExchangeWorkflowService;
import com.syntheticexchange.service.FhirService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Identity-scoped exchange API. Organization and patient scope always comes
 * from the authenticated database principal; callers cannot select an acting
 * user, organization, or patient identity in request headers or bodies.
 */
@Validated
@RestController
@RequestMapping(path = "/api", produces = MediaType.APPLICATION_JSON_VALUE)
public class ExchangeController {
    private final ExchangeWorkflowService workflowService;
    private final FhirService fhirService;

    public ExchangeController(ExchangeWorkflowService workflowService, FhirService fhirService) {
        this.workflowService = workflowService;
        this.fhirService = fhirService;
    }

    @GetMapping("/organizations")
    public List<OrganizationResponse> organizations(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.listOrganizations(principal);
    }

    @GetMapping("/patients")
    public List<PatientResponse> patients(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.listPatients(principal);
    }

    @GetMapping("/transfers")
    public List<TransferResponse> transfers(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.listTransfers(principal);
    }

    @PostMapping(path = "/transfers", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('ROLE_FACILITY_USER')")
    public TransferResponse createTransfer(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody TransferCreateRequest request,
            HttpServletRequest servletRequest
    ) {
        return workflowService.createTransfer(
                principal,
                request,
                CorrelationIdFilter.get(servletRequest)
        );
    }

    @GetMapping("/consents")
    public List<ConsentResponse> consents(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.listConsents(principal);
    }

    @PostMapping(path = "/consents/{consentId}/decision", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('ROLE_PATIENT')")
    public ConsentResponse decideConsent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String consentId,
            @Valid @RequestBody ConsentDecisionRequest request
    ) {
        return workflowService.decideConsent(principal, consentId, request);
    }

    @PostMapping("/consents/{consentId}/revoke")
    @PreAuthorize("hasAuthority('ROLE_PATIENT')")
    public ConsentResponse revokeConsent(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String consentId
    ) {
        return workflowService.revokeConsent(principal, consentId);
    }

    @PostMapping(path = "/transfers/{transferId}/validate-and-deliver",
            consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('ROLE_FACILITY_USER')")
    public TransferValidationResponse validateAndDeliver(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String transferId,
            @RequestBody(required = false) ValidateAndDeliverRequest request
    ) {
        return workflowService.validateAndDeliver(principal, transferId, request);
    }

    @PostMapping("/transfers/{transferId}/access")
    @PreAuthorize("hasAuthority('ROLE_FACILITY_USER')")
    public TransferAccessResponse accessTransfer(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String transferId
    ) {
        return workflowService.access(principal, transferId);
    }

    @GetMapping("/transfers/{transferId}/audits")
    public List<AuditEventResponse> transferAudits(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String transferId
    ) {
        return workflowService.listAudits(principal, transferId);
    }

    @GetMapping("/audits/chain")
    public AuditChainResponse auditChain(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.verifyAuditChain(principal);
    }

    @GetMapping("/dashboard/readiness")
    public ReadinessResponse readiness(@AuthenticationPrincipal UserPrincipal principal) {
        return workflowService.readiness(principal);
    }

    @PostMapping(path = "/fhir/validate", consumes = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('ROLE_FACILITY_USER')")
    public FhirValidationResultDto validateFhir(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody JsonNode request
    ) {
        JsonNode bundle = request.has("bundle") ? request.get("bundle") : request;
        return workflowService.validateStandalone(principal, bundle.toString());
    }

    @GetMapping("/fhir/synthetic/{patientId}")
    @PreAuthorize("hasAuthority('ROLE_FACILITY_USER')")
    public JsonNode syntheticBundle(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable @Size(max = 128) String patientId
    ) {
        return workflowService.syntheticBundle(principal, patientId);
    }

    @GetMapping("/fhir/resource-types")
    public Set<String> supportedResourceTypes(@AuthenticationPrincipal UserPrincipal principal) {
        workflowService.listOrganizations(principal);
        return new TreeSet<>(fhirService.syntheticSelectableResourceTypes());
    }

    @GetMapping("/fhir/resource-type-catalog")
    public List<FhirResourceTypeCatalogItem> resourceTypeCatalog(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        workflowService.listOrganizations(principal);
        return fhirService.resourceTypeCatalog();
    }
}
