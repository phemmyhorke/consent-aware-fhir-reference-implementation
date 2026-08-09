package com.syntheticexchange.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.syntheticexchange.domain.AuditOutcome;
import com.syntheticexchange.domain.ConsentAction;
import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.domain.TransferEntity;
import com.syntheticexchange.domain.TransferStatus;
import com.syntheticexchange.domain.UserRole;
import com.syntheticexchange.dto.AuditChainResponse;
import com.syntheticexchange.dto.AuditEventResponse;
import com.syntheticexchange.dto.ConsentDecisionRequest;
import com.syntheticexchange.dto.ConsentResponse;
import com.syntheticexchange.dto.OrganizationResponse;
import com.syntheticexchange.dto.PatientResponse;
import com.syntheticexchange.dto.ReadinessResponse;
import com.syntheticexchange.dto.TransferAccessResponse;
import com.syntheticexchange.dto.TransferCreateRequest;
import com.syntheticexchange.dto.TransferResponse;
import com.syntheticexchange.dto.TransferValidationResponse;
import com.syntheticexchange.dto.ValidateAndDeliverRequest;
import com.syntheticexchange.dto.fhir.AuditActorDto;
import com.syntheticexchange.dto.fhir.AuditChainVerificationDto;
import com.syntheticexchange.dto.fhir.AuditRecordDto;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;
import com.syntheticexchange.repository.ConsentRepository;
import com.syntheticexchange.repository.OrganizationRepository;
import com.syntheticexchange.repository.PatientRepository;
import com.syntheticexchange.repository.TransferRepository;
import com.syntheticexchange.security.UserPrincipal;
import com.syntheticexchange.web.error.BadRequestApiException;
import com.syntheticexchange.web.error.ConflictApiException;
import com.syntheticexchange.web.error.ForbiddenApiException;
import com.syntheticexchange.web.error.NotFoundApiException;
import com.syntheticexchange.web.error.UnprocessableEntityApiException;
import org.hl7.fhir.r4.model.Bundle;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ExchangeWorkflowService {
    private static final Duration DEFAULT_CONSENT_DURATION = Duration.ofDays(7);
    private static final Duration DEFAULT_DATA_PERIOD = Duration.ofDays(365);
    private static final Duration MAXIMUM_CONSENT_DURATION = Duration.ofDays(90);
    private static final String VALIDATED_RESOURCE_TYPES_PREFIX =
            "Validated FHIR R4 resource types: ";
    private static final List<ConsentAction> REQUESTED_ACTIONS =
            List.of(ConsentAction.DISCLOSE, ConsentAction.ACCESS);

    private final OrganizationRepository organizationRepository;
    private final PatientRepository patientRepository;
    private final ConsentRepository consentRepository;
    private final TransferRepository transferRepository;
    private final ConsentGuard consentGuard;
    private final FhirService fhirService;
    private final SyntheticFhirFactory syntheticFhirFactory;
    private final EnvelopeCryptoService envelopeCryptoService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ExchangeWorkflowService(
            OrganizationRepository organizationRepository,
            PatientRepository patientRepository,
            ConsentRepository consentRepository,
            TransferRepository transferRepository,
            ConsentGuard consentGuard,
            FhirService fhirService,
            SyntheticFhirFactory syntheticFhirFactory,
            EnvelopeCryptoService envelopeCryptoService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.organizationRepository = organizationRepository;
        this.patientRepository = patientRepository;
        this.consentRepository = consentRepository;
        this.transferRepository = transferRepository;
        this.consentGuard = consentGuard;
        this.fhirService = fhirService;
        this.syntheticFhirFactory = syntheticFhirFactory;
        this.envelopeCryptoService = envelopeCryptoService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<OrganizationResponse> listOrganizations(UserPrincipal principal) {
        requirePrincipal(principal);
        return organizationRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(this::toOrganization)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PatientResponse> listPatients(UserPrincipal principal) {
        requirePrincipal(principal);
        if (principal.role() == UserRole.PATIENT) {
            return List.of(toPatient(requirePatient(principal.patientId())));
        }
        if (principal.role() == UserRole.SYSTEM_AUDITOR) {
            return patientRepository.findAllByOrderByDisplayNameAsc().stream()
                    .map(this::toPatient).toList();
        }
        requireFacility(principal);
        return patientRepository.findByManagingOrganizationIdOrderByDisplayNameAsc(
                        principal.organizationId())
                .stream().map(this::toPatient).toList();
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> listTransfers(UserPrincipal principal) {
        return visibleTransfers(principal).stream().map(this::toTransfer).toList();
    }

    @Transactional
    public TransferResponse createTransfer(
            UserPrincipal principal,
            TransferCreateRequest request,
            String correlationId
    ) {
        requireFacility(principal);
        PatientEntity patient = patientRepository.findByIdAndManagingOrganizationId(
                        request.patientId(), principal.organizationId())
                .orElseThrow(() -> denied("PATIENT_SCOPE_DENIED",
                        "The patient is not managed by the signed-in organization."));
        OrganizationEntity recipient = organizationRepository.findById(request.recipientOrganizationId())
                .filter(OrganizationEntity::isActive)
                .orElseThrow(() -> notFound("RECIPIENT_NOT_FOUND", "Recipient organization was not found."));
        if (principal.organizationId().equals(recipient.getId())) {
            throw badRequest("SAME_ORGANIZATION", "Sender and recipient organizations must differ.");
        }
        OrganizationEntity sender = organizationRepository.findById(principal.organizationId())
                .orElseThrow(() -> notFound("ORGANIZATION_NOT_FOUND", "Sender organization was not found."));

        PurposeOfUse purpose = request.purposeOfUse() != null
                ? request.purposeOfUse()
                : request.purpose() == null ? PurposeOfUse.TREATMENT : request.purpose();
        List<String> resources = normalizeRequestedResources(request);
        Instant now = Instant.now();
        Instant effectiveAt = request.effectiveAt() == null ? now : request.effectiveAt();
        Instant expiresAt = request.expiresAt() == null
                ? effectiveAt.plus(DEFAULT_CONSENT_DURATION)
                : request.expiresAt();
        validateConsentWindow(effectiveAt, expiresAt);
        Instant dataPeriodEnd = request.dataPeriodEnd() == null
                ? effectiveAt
                : request.dataPeriodEnd();
        Instant dataPeriodStart = request.dataPeriodStart() == null
                ? dataPeriodEnd.minus(DEFAULT_DATA_PERIOD)
                : request.dataPeriodStart();
        validateDataPeriod(dataPeriodStart, dataPeriodEnd);

        ConsentEntity consent = new ConsentEntity();
        consent.setId("consent-" + UUID.randomUUID());
        consent.setPatient(patient);
        consent.setRequesterOrganization(sender);
        consent.setRecipientOrganization(recipient);
        consent.setPurpose(purpose);
        consent.setResourceTypes(String.join(",", resources));
        consent.setStatus(ConsentStatus.PENDING);
        consent.setEffectiveAt(effectiveAt);
        consent.setExpiresAt(expiresAt);
        consent.setDataPeriodStart(dataPeriodStart);
        consent.setDataPeriodEnd(dataPeriodEnd);
        consent.setCreatedAt(now);
        consent.setUpdatedAt(now);
        consent = consentRepository.saveAndFlush(consent);

        TransferEntity transfer = new TransferEntity();
        transfer.setId("transfer-" + UUID.randomUUID());
        transfer.setConsent(consent);
        transfer.setPatient(patient);
        transfer.setSenderOrganization(sender);
        transfer.setRecipientOrganization(recipient);
        transfer.setPurpose(purpose);
        transfer.setResourceTypes(String.join(",", resources));
        transfer.setStatus(TransferStatus.REQUESTED);
        transfer.setCorrelationId(normalizeCorrelationId(correlationId));
        transfer.setExpiresAt(expiresAt);
        transfer.setCreatedAt(now);
        transfer.setUpdatedAt(now);
        transfer = transferRepository.saveAndFlush(transfer);

        audit(transfer, principal, "TRANSFER_REQUESTED", AuditOutcome.SUCCESS,
                "Synthetic FHIR transfer requested");
        transfer.setStatus(TransferStatus.CONSENT_PENDING);
        transfer.setUpdatedAt(Instant.now());
        transfer = transferRepository.saveAndFlush(transfer);
        audit(transfer, principal, "CONSENT_PENDING", AuditOutcome.SUCCESS,
                "Patient consent decision is pending");
        return toTransfer(transfer);
    }

    @Transactional(readOnly = true)
    public List<ConsentResponse> listConsents(UserPrincipal principal) {
        requirePrincipal(principal);
        List<ConsentEntity> consents = switch (principal.role()) {
            case PATIENT -> consentRepository.findByPatientIdOrderByCreatedAtDesc(principal.patientId());
            case FACILITY_USER -> consentRepository.findVisibleToOrganization(requireFacility(principal));
            case SYSTEM_AUDITOR -> consentRepository.findAllByOrderByCreatedAtDesc();
        };
        return consents.stream().map(this::toConsent).toList();
    }

    @Transactional
    public ConsentResponse decideConsent(
            UserPrincipal principal,
            String consentId,
            ConsentDecisionRequest request
    ) {
        ConsentEntity consent = requireConsent(consentId);
        consentGuard.requirePatientOwner(consent, principal);
        if (consent.getStatus() != ConsentStatus.PENDING) {
            throw conflict("CONSENT_ALREADY_DECIDED", "This consent request already has a decision.");
        }
        String decision = request.decision().strip().toUpperCase(Locale.ROOT);
        ConsentStatus consentStatus;
        TransferStatus transferStatus;
        String eventType;
        if ("APPROVE".equals(decision)) {
            consentStatus = ConsentStatus.APPROVED;
            transferStatus = TransferStatus.APPROVED;
            eventType = "CONSENT_APPROVED";
        } else if ("DENY".equals(decision)) {
            consentStatus = ConsentStatus.DENIED;
            transferStatus = TransferStatus.DENIED;
            eventType = "CONSENT_DENIED";
        } else {
            throw badRequest("INVALID_CONSENT_DECISION", "Decision must be APPROVE or DENY.");
        }

        Instant now = Instant.now();
        consent.setStatus(consentStatus);
        consent.setDecisionAt(now);
        consent.setUpdatedAt(now);
        consent = consentRepository.saveAndFlush(consent);
        TransferEntity transfer = requireTransferForConsent(consent.getId());
        transfer.setStatus(transferStatus);
        transfer.setUpdatedAt(now);
        transfer = transferRepository.saveAndFlush(transfer);
        audit(transfer, principal, eventType, AuditOutcome.SUCCESS,
                consentStatus == ConsentStatus.APPROVED
                        ? "Patient approved scoped consent"
                        : "Patient denied scoped consent");
        return toConsent(consent);
    }

    @Transactional
    public ConsentResponse revokeConsent(UserPrincipal principal, String consentId) {
        ConsentEntity consent = requireConsent(consentId);
        consentGuard.requirePatientOwner(consent, principal);
        if (consent.getStatus() == ConsentStatus.REVOKED) {
            return toConsent(consent);
        }
        if (consent.getStatus() != ConsentStatus.APPROVED) {
            throw conflict("CONSENT_NOT_REVOCABLE", "Only an approved consent can be revoked.");
        }
        Instant now = Instant.now();
        consent.setStatus(ConsentStatus.REVOKED);
        consent.setUpdatedAt(now);
        consent = consentRepository.saveAndFlush(consent);
        TransferEntity transfer = requireTransferForConsent(consent.getId());
        transfer.setStatus(TransferStatus.REVOKED);
        transfer.setUpdatedAt(now);
        transfer = transferRepository.saveAndFlush(transfer);
        audit(transfer, principal, "CONSENT_REVOKED", AuditOutcome.SUCCESS,
                "Patient revoked scoped consent");
        return toConsent(consent);
    }

    @Transactional(noRollbackFor = ForbiddenApiException.class)
    public TransferValidationResponse validateAndDeliver(
            UserPrincipal principal,
            String transferId,
            ValidateAndDeliverRequest request
    ) {
        TransferEntity transfer = requireTransfer(transferId);
        try {
            Set<String> approvedScope = fhirService.parseResourceTypeScope(transfer.getResourceTypes());
            consentGuard.requireDeliveryAllowed(transfer, principal, approvedScope);
            if (transfer.getStatus() != TransferStatus.APPROVED
                    && transfer.getStatus() != TransferStatus.FHIR_VALIDATED) {
                audit(transfer, principal, "AUTHORIZATION_DENIED", AuditOutcome.DENIED,
                        "Transfer state does not permit validation or delivery");
                throw conflict("TRANSFER_NOT_APPROVED", "An approved transfer is required before delivery.");
            }
            audit(transfer, principal, "AUTHORIZATION_GRANTED", AuditOutcome.SUCCESS,
                    "Sending organization and consent scope verified");

            Bundle bundle = buildBundle(transfer, request, approvedScope);
            FhirValidationResultDto validation = fhirService.validateBundle(bundle, approvedScope);
            if (!validation.valid()) {
                throw new FhirValidationException("FHIR Bundle failed validation", validation.issues());
            }

            transfer.setStatus(TransferStatus.FHIR_VALIDATED);
            transfer.setUpdatedAt(Instant.now());
            transfer = transferRepository.saveAndFlush(transfer);
            audit(transfer, principal, "FHIR_VALIDATED", AuditOutcome.SUCCESS,
                    VALIDATED_RESOURCE_TYPES_PREFIX + String.join(", ",
                            validation.resourceTypes().stream().sorted().toList()));

            String bundleJson = fhirService.encodeBundle(bundle);
            transfer = envelopeCryptoService.encryptAndSign(transfer, bundleJson);
            audit(transfer, principal, "ENCRYPTED", AuditOutcome.SUCCESS,
                    "FHIR package encrypted, wrapped, and signed");
            audit(transfer, principal, "UPLOADED", AuditOutcome.SUCCESS,
                    "Protected FHIR package uploaded to recipient delivery storage");

            transfer.setStatus(TransferStatus.DELIVERED);
            transfer.setDeliveredAt(Instant.now());
            transfer.setUpdatedAt(Instant.now());
            transfer = transferRepository.saveAndFlush(transfer);
            audit(transfer, principal, "DELIVERED", AuditOutcome.SUCCESS,
                    "Signed FHIR package delivered to the recipient organization");
            return new TransferValidationResponse(toTransfer(transfer), validation, json(bundleJson));
        } catch (ForbiddenApiException exception) {
            audit(transfer, principal, "AUTHORIZATION_DENIED", AuditOutcome.DENIED,
                    exception.code());
            throw exception;
        } catch (FhirValidationException exception) {
            audit(transfer, principal, "FHIR_VALIDATION_FAILED", AuditOutcome.FAILURE,
                    "FHIR validation returned " + exception.getIssues().size() + " issue(s)");
            throw exception;
        } catch (RuntimeException exception) {
            audit(transfer, principal, "DELIVERY_FAILED", AuditOutcome.FAILURE,
                    safeFailureType(exception));
            throw exception;
        }
    }

    @Transactional(noRollbackFor = ForbiddenApiException.class)
    public TransferAccessResponse access(UserPrincipal principal, String transferId) {
        TransferEntity transfer = requireTransfer(transferId);
        try {
            Set<String> approvedScope = fhirService.parseResourceTypeScope(transfer.getResourceTypes());
            consentGuard.requireAccessAllowed(transfer, principal, approvedScope);
            if (transfer.getStatus() != TransferStatus.DELIVERED
                    && transfer.getStatus() != TransferStatus.ACCESSED) {
                throw denied("TRANSFER_NOT_DELIVERED", "This transfer is not available for access.");
            }
            audit(transfer, principal, "AUTHORIZATION_GRANTED", AuditOutcome.SUCCESS,
                    "Recipient organization and active consent verified");

            String bundleJson = envelopeCryptoService.verifyAndDecrypt(
                    transfer, principal.organizationId());
            FhirValidationResultDto validation = fhirService.validateBundleJson(bundleJson, approvedScope);
            if (!validation.valid()) {
                audit(transfer, principal, "PACKAGE_TAMPERED", AuditOutcome.TAMPERED,
                        "Decrypted FHIR package no longer validates");
                throw unprocessable("PACKAGE_VALIDATION_FAILED",
                        "The protected FHIR package failed integrity validation.");
            }
            audit(transfer, principal, "DECRYPTED", AuditOutcome.SUCCESS,
                    "Signature and ciphertext verified before decryption");
            audit(transfer, principal, "DOWNLOADED", AuditOutcome.SUCCESS,
                    "Authorized recipient downloaded the verified FHIR package");

            transfer.setStatus(TransferStatus.ACCESSED);
            transfer.setAccessedAt(Instant.now());
            transfer.setUpdatedAt(Instant.now());
            transfer = transferRepository.saveAndFlush(transfer);
            audit(transfer, principal, "VIEWED", AuditOutcome.SUCCESS,
                    "Authorized recipient viewed the synthetic FHIR Bundle");
            return new TransferAccessResponse(
                    toTransfer(transfer),
                    json(bundleJson),
                    transfer.getConsent().getStatus(),
                    "VERIFIED",
                    "VALID",
                    transfer.getStatus()
            );
        } catch (ForbiddenApiException exception) {
            audit(transfer, principal, "AUTHORIZATION_DENIED", AuditOutcome.DENIED,
                    exception.code());
            throw exception;
        } catch (EnvelopeVerificationException exception) {
            audit(transfer, principal, "PACKAGE_TAMPERED", AuditOutcome.TAMPERED,
                    "Package authenticity or integrity verification failed");
            throw unprocessable("PACKAGE_INTEGRITY_FAILED",
                    "The protected package failed authenticity or integrity verification.");
        }
    }

    @Transactional(readOnly = true)
    public List<AuditEventResponse> listAudits(UserPrincipal principal, String transferId) {
        TransferEntity transfer = requireTransfer(transferId);
        requireVisible(transfer, principal);
        return auditService.listByCorrelation(transfer.getCorrelationId()).stream()
                .map(record -> toAuditEvent(record, transfer))
                .toList();
    }

    @Transactional(readOnly = true)
    public AuditChainResponse verifyAuditChain(UserPrincipal principal) {
        requirePrincipal(principal);
        AuditChainVerificationDto verification = auditService.verifyChain();
        List<AuditEventResponse> visibleEvents = visibleTransfers(principal).stream()
                .flatMap(transfer -> auditService.listByCorrelation(transfer.getCorrelationId()).stream()
                        .map(record -> toAuditEvent(record, transfer)))
                .sorted(Comparator.comparing(AuditEventResponse::sequence))
                .toList();
        return new AuditChainResponse(
                verification.valid(), verification.valid(), verification.recordsChecked(),
                verification.firstInvalidSequence(), verification.message(), visibleEvents);
    }

    /**
     * Computes readiness only from transfers visible to the authenticated principal and their
     * persisted audit evidence. Transfer completeness, coding, active-consent coverage, and audit
     * completeness use visible transfers as their denominator. Bundle validity uses transfers with
     * a recorded validation outcome; provenance uses successfully validated Bundles; integrity uses
     * transfers with a recorded verification outcome. The response includes each evidence
     * denominator so clients can distinguish a measured zero from a view with no evidence yet.
     */
    @Transactional(readOnly = true)
    public ReadinessResponse readiness(UserPrincipal principal) {
        List<TransferEntity> transfers = visibleTransfers(principal);
        List<TransferReadinessEvidence> evidence = transfers.stream()
                .map(transfer -> new TransferReadinessEvidence(
                        transfer,
                        auditService.listByCorrelation(transfer.getCorrelationId())
                ))
                .toList();

        long completeTransfers = transfers.stream().filter(this::hasCompleteTransferRecord).count();
        long codedTransfers = transfers.stream().filter(this::hasSupportedCoding).count();
        long activeConsents = transfers.stream().filter(this::consentEligible).count();

        List<TransferReadinessEvidence> validationAttempts = evidence.stream()
                .filter(item -> latestValidationEvent(item.audits()).isPresent())
                .toList();
        List<TransferReadinessEvidence> validBundles = validationAttempts.stream()
                .filter(item -> latestValidationEvent(item.audits())
                        .filter(event -> "FHIR_VALIDATED".equals(event.eventType())
                                && event.outcome() == AuditOutcome.SUCCESS)
                        .isPresent())
                .toList();

        long completeProvenance = validBundles.stream()
                .filter(item -> latestValidationEvent(item.audits())
                        .filter(event -> validationEvidenceContainsResourceType(event, "Provenance"))
                        .isPresent())
                .count();
        long completeAuditTrails = evidence.stream()
                .filter(this::hasCompleteAuditTrail)
                .count();

        List<TransferReadinessEvidence> integrityAttempts = evidence.stream()
                .filter(item -> latestIntegrityEvent(item.audits()).isPresent())
                .toList();
        long verifiedPackages = integrityAttempts.stream()
                .filter(item -> latestIntegrityEvent(item.audits())
                        .filter(event -> "DECRYPTED".equals(event.eventType())
                                && event.outcome() == AuditOutcome.SUCCESS)
                        .isPresent())
                .count();
        long blockedRequests = evidence.stream()
                .filter(item -> item.audits().stream()
                        .anyMatch(event -> event.outcome() == AuditOutcome.DENIED))
                .count();

        double completeness = rate(completeTransfers, transfers.size());
        double codingCoverage = rate(codedTransfers, transfers.size());
        double validFhirBundleRate = rate(validBundles.size(), validationAttempts.size());
        double activeConsentCoverage = rate(activeConsents, transfers.size());
        double provenanceCompleteness = rate(completeProvenance, validBundles.size());
        double auditEventCompleteness = rate(completeAuditTrails, transfers.size());
        double integrityVerificationRate = rate(verifiedPackages, integrityAttempts.size());

        return new ReadinessResponse(
                completeness,
                codingCoverage,
                provenanceCompleteness,
                activeConsentCoverage,
                validFhirBundleRate,
                validFhirBundleRate,
                activeConsentCoverage,
                auditEventCompleteness,
                integrityVerificationRate,
                blockedRequests,
                fhirService.supportedResourceTypes().size(),
                transfers.size(),
                completeTransfers,
                codedTransfers,
                validationAttempts.size(),
                validBundles.size(),
                integrityAttempts.size(),
                activeConsents,
                transfers.size(),
                validBundles.size(),
                validationAttempts.size(),
                completeProvenance,
                validBundles.size(),
                completeAuditTrails,
                transfers.size(),
                verifiedPackages,
                fhirService.syntheticGeneratedResourceTypes().size(),
                fhirService.additionalValidatedResourceTypes().size(),
                fhirService.supportedResourceTypes().size()
        );
    }

    @Transactional(readOnly = true)
    public JsonNode syntheticBundle(UserPrincipal principal, String patientId) {
        requireFacility(principal);
        TransferEntity transfer = transferRepository.findVisibleToOrganization(principal.organizationId())
                .stream()
                .filter(candidate -> candidate.getPatient().getId().equals(patientId))
                .filter(candidate -> candidate.getSenderOrganization().getId()
                        .equals(principal.organizationId()))
                .filter(candidate -> candidate.getConsent().getStatus() == ConsentStatus.APPROVED)
                .findFirst()
                .orElseThrow(() -> denied("APPROVED_CONSENT_REQUIRED",
                        "An approved scoped transfer is required before generating a Bundle."));
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                transfer.getPatient(), transfer.getSenderOrganization(),
                transfer.getRecipientOrganization(), transfer.getConsent(),
                fhirService.parseResourceTypeScope(transfer.getResourceTypes()));
        return json(fhirService.encodeBundle(bundle));
    }

    public FhirValidationResultDto validateStandalone(UserPrincipal principal, String bundleJson) {
        requireFacility(principal);
        Bundle bundle = null;
        FhirValidationResultDto result;
        try {
            bundle = fhirService.parseBundleStrict(bundleJson);
            syntheticFhirFactory.requireSyntheticLabels(bundle);
            result = fhirService.validateBundle(bundle);
        } catch (FhirValidationException exception) {
            result = new FhirValidationResultDto(
                    false,
                    exception.getIssues(),
                    bundle == null ? Set.of() : fhirService.collectResourceTypes(bundle)
            );
        }
        auditService.record(
                "validation-" + UUID.randomUUID(),
                result.valid() ? "FHIR_VALIDATION_SUCCEEDED" : "FHIR_VALIDATION_FAILED",
                actor(principal), "Bundle", "standalone",
                result.valid() ? AuditOutcome.SUCCESS : AuditOutcome.FAILURE,
                "Standalone synthetic FHIR validation");
        return result;
    }

    private Bundle buildBundle(
            TransferEntity transfer,
            ValidateAndDeliverRequest request,
            Collection<String> approvedScope
    ) {
        boolean synthetic = request == null || Boolean.TRUE.equals(request.useSynthetic());
        if (request != null && request.bundleJson() != null && !request.bundleJson().isBlank()) {
            Bundle bundle = fhirService.parseBundleStrict(request.bundleJson());
            syntheticFhirFactory.requireAuthorizedSyntheticBundle(bundle, transfer.getPatient());
            syntheticFhirFactory.addApprovedConsent(bundle, transfer.getConsent());
            return syntheticFhirFactory.addExchangeProvenance(
                    bundle, transfer.getSenderOrganization(), transfer.getRecipientOrganization());
        }
        if (request != null && request.bundle() != null && !request.bundle().isNull()) {
            Bundle bundle = fhirService.parseBundleStrict(request.bundle().toString());
            syntheticFhirFactory.requireAuthorizedSyntheticBundle(bundle, transfer.getPatient());
            syntheticFhirFactory.addApprovedConsent(bundle, transfer.getConsent());
            return syntheticFhirFactory.addExchangeProvenance(
                    bundle, transfer.getSenderOrganization(), transfer.getRecipientOrganization());
        }
        if (!synthetic) {
            throw badRequest("FHIR_BUNDLE_REQUIRED", "A FHIR Bundle or useSynthetic=true is required.");
        }
        return syntheticFhirFactory.createTransferBundle(
                transfer.getPatient(), transfer.getSenderOrganization(),
                transfer.getRecipientOrganization(), transfer.getConsent(), approvedScope);
    }

    private List<TransferEntity> visibleTransfers(UserPrincipal principal) {
        requirePrincipal(principal);
        return switch (principal.role()) {
            case PATIENT -> transferRepository.findByPatientIdOrderByCreatedAtDesc(principal.patientId());
            case FACILITY_USER -> transferRepository.findVisibleToOrganization(requireFacility(principal));
            case SYSTEM_AUDITOR -> transferRepository.findAllByOrderByCreatedAtDesc();
        };
    }

    private void requireVisible(TransferEntity transfer, UserPrincipal principal) {
        requirePrincipal(principal);
        boolean visible = switch (principal.role()) {
            case PATIENT -> principal.patientId().equals(transfer.getPatient().getId());
            case FACILITY_USER -> principal.organizationId().equals(transfer.getSenderOrganization().getId())
                    || principal.organizationId().equals(transfer.getRecipientOrganization().getId());
            case SYSTEM_AUDITOR -> true;
        };
        if (!visible) {
            audit(transfer, principal, "AUTHORIZATION_DENIED", AuditOutcome.DENIED,
                    "Object-level authorization denied");
            throw denied("TRANSFER_SCOPE_DENIED", "This transfer is outside the signed-in identity scope.");
        }
    }

    private String requireFacility(UserPrincipal principal) {
        requirePrincipal(principal);
        if (principal.role() != UserRole.FACILITY_USER || principal.organizationId() == null) {
            throw denied("FACILITY_ROLE_REQUIRED", "A facility identity is required.");
        }
        return principal.organizationId();
    }

    private void requirePrincipal(UserPrincipal principal) {
        if (principal == null) {
            throw denied("AUTHENTICATION_REQUIRED", "Authentication is required.");
        }
    }

    private PatientEntity requirePatient(String patientId) {
        return patientRepository.findById(patientId)
                .orElseThrow(() -> notFound("PATIENT_NOT_FOUND", "Patient was not found."));
    }

    private ConsentEntity requireConsent(String consentId) {
        return consentRepository.findById(consentId)
                .orElseThrow(() -> notFound("CONSENT_NOT_FOUND", "Consent was not found."));
    }

    private TransferEntity requireTransfer(String transferId) {
        return transferRepository.findById(transferId)
                .orElseThrow(() -> notFound("TRANSFER_NOT_FOUND", "Transfer was not found."));
    }

    private TransferEntity requireTransferForConsent(String consentId) {
        return transferRepository.findByConsentId(consentId)
                .orElseThrow(() -> notFound("TRANSFER_NOT_FOUND", "Consent transfer was not found."));
    }

    private List<String> normalizeRequestedResources(TransferCreateRequest request) {
        List<String> requested = request.requestedResourceTypes() == null
                || request.requestedResourceTypes().isEmpty()
                ? request.resourceTypes()
                : request.requestedResourceTypes();
        if (requested == null || requested.isEmpty()) {
            requested = List.of("Patient", "Encounter", "Observation", "Condition");
        }
        Set<String> normalized = new LinkedHashSet<>(fhirService.normalizeResourceTypes(requested));
        for (String resourceType : normalized) {
            if (!fhirService.supportedResourceTypes().contains(resourceType)) {
                throw badRequest("UNSUPPORTED_RESOURCE_TYPE",
                        resourceType + " is not supported by this exchange.");
            }
            boolean syntheticRequest = !Boolean.FALSE.equals(request.useSynthetic());
            boolean syntheticAvailable = fhirService.syntheticSelectableResourceTypes().contains(resourceType)
                    || fhirService.automaticExchangeResourceTypes().contains(resourceType);
            if (syntheticRequest && !syntheticAvailable) {
                throw badRequest("SYNTHETIC_RESOURCE_NOT_AVAILABLE",
                        resourceType + " synthetic generation is planned but not yet available.");
            }
        }
        if (!normalized.contains("Patient")) {
            throw badRequest("PATIENT_RESOURCE_REQUIRED",
                    "Patient must be included in the permitted resource types.");
        }
        normalized.addAll(fhirService.automaticExchangeResourceTypes());
        return List.copyOf(normalized);
    }

    private void validateConsentWindow(Instant effectiveAt, Instant expiresAt) {
        if (expiresAt == null || !expiresAt.isAfter(effectiveAt)) {
            throw badRequest("INVALID_CONSENT_WINDOW", "Expiration must be after the effective time.");
        }
        if (Duration.between(effectiveAt, expiresAt).compareTo(MAXIMUM_CONSENT_DURATION) > 0) {
            throw badRequest("CONSENT_WINDOW_TOO_LONG", "Consent may not exceed 90 days in this demo.");
        }
    }

    private void validateDataPeriod(Instant dataPeriodStart, Instant dataPeriodEnd) {
        if (dataPeriodStart == null || dataPeriodEnd == null || !dataPeriodEnd.isAfter(dataPeriodStart)) {
            throw badRequest("INVALID_DATA_PERIOD", "The requested data period end must be after its start.");
        }
    }

    private boolean consentEligible(TransferEntity transfer) {
        Instant now = Instant.now();
        return transfer.getConsent().getStatus() == ConsentStatus.APPROVED
                && !transfer.getConsent().getEffectiveAt().isAfter(now)
                && transfer.getConsent().getExpiresAt().isAfter(now)
                && transfer.getExpiresAt().isAfter(now);
    }

    private boolean hasCompleteTransferRecord(TransferEntity transfer) {
        return transfer.getId() != null
                && transfer.getConsent() != null
                && transfer.getPatient() != null
                && transfer.getSenderOrganization() != null
                && transfer.getRecipientOrganization() != null
                && transfer.getPurpose() != null
                && transfer.getResourceTypes() != null
                && !transfer.getResourceTypes().isBlank()
                && transfer.getStatus() != null
                && transfer.getCorrelationId() != null
                && !transfer.getCorrelationId().isBlank()
                && transfer.getExpiresAt() != null
                && transfer.getCreatedAt() != null
                && transfer.getUpdatedAt() != null;
    }

    private boolean hasSupportedCoding(TransferEntity transfer) {
        if (transfer.getPurpose() == null
                || transfer.getPurpose().actReasonCode() == null
                || transfer.getPurpose().actReasonCode().isBlank()) {
            return false;
        }
        Set<String> resourceTypes = fhirService.parseResourceTypeScope(transfer.getResourceTypes());
        return !resourceTypes.isEmpty()
                && fhirService.supportedResourceTypes().containsAll(resourceTypes);
    }

    private boolean hasCompleteAuditRecord(AuditRecordDto record) {
        return record.eventType() != null
                && !record.eventType().isBlank()
                && record.outcome() != null
                && record.fhirAuditEventJson() != null
                && !record.fhirAuditEventJson().isBlank()
                && record.recordHash() != null
                && !record.recordHash().isBlank();
    }

    private boolean hasCompleteAuditTrail(TransferReadinessEvidence evidence) {
        if (evidence.audits().isEmpty()
                || evidence.audits().stream().anyMatch(record -> !hasCompleteAuditRecord(record))) {
            return false;
        }
        Set<String> requiredSuccessfulEvents = switch (evidence.transfer().getStatus()) {
            case REQUESTED, CONSENT_PENDING -> Set.of("TRANSFER_REQUESTED");
            case APPROVED -> Set.of("TRANSFER_REQUESTED", "CONSENT_APPROVED");
            case DENIED -> Set.of("TRANSFER_REQUESTED", "CONSENT_DENIED");
            case FHIR_VALIDATED -> Set.of(
                    "TRANSFER_REQUESTED", "CONSENT_APPROVED", "FHIR_VALIDATED");
            case ENCRYPTED -> Set.of(
                    "TRANSFER_REQUESTED", "CONSENT_APPROVED", "FHIR_VALIDATED", "ENCRYPTED");
            case DELIVERED -> Set.of(
                    "TRANSFER_REQUESTED", "CONSENT_APPROVED", "FHIR_VALIDATED",
                    "ENCRYPTED", "UPLOADED", "DELIVERED");
            case ACCESSED -> Set.of(
                    "TRANSFER_REQUESTED", "CONSENT_APPROVED", "FHIR_VALIDATED",
                    "ENCRYPTED", "UPLOADED", "DELIVERED", "DECRYPTED", "DOWNLOADED", "VIEWED");
            case EXPIRED -> Set.of("TRANSFER_REQUESTED");
            case REVOKED -> Set.of("TRANSFER_REQUESTED", "CONSENT_APPROVED", "CONSENT_REVOKED");
        };
        boolean successfulLifecycleComplete = requiredSuccessfulEvents.stream()
                .allMatch(requiredEvent -> evidence.audits().stream()
                        .anyMatch(event -> requiredEvent.equals(event.eventType())
                                && event.outcome() == AuditOutcome.SUCCESS));
        boolean expirationDenialRecorded = evidence.transfer().getStatus() != TransferStatus.EXPIRED
                || evidence.audits().stream().anyMatch(event -> "AUTHORIZATION_DENIED".equals(event.eventType())
                        && event.outcome() == AuditOutcome.DENIED);
        return successfulLifecycleComplete && expirationDenialRecorded;
    }

    private boolean validationEvidenceContainsResourceType(AuditRecordDto record, String resourceType) {
        if (record.detail() == null || !record.detail().startsWith(VALIDATED_RESOURCE_TYPES_PREFIX)) {
            return false;
        }
        return List.of(record.detail().substring(VALIDATED_RESOURCE_TYPES_PREFIX.length()).split(","))
                .stream()
                .map(String::strip)
                .anyMatch(resourceType::equals);
    }

    private Optional<AuditRecordDto> latestValidationEvent(List<AuditRecordDto> audits) {
        return latestEvent(audits, Set.of("FHIR_VALIDATED", "FHIR_VALIDATION_FAILED"));
    }

    private Optional<AuditRecordDto> latestIntegrityEvent(List<AuditRecordDto> audits) {
        return latestEvent(audits, Set.of("DECRYPTED", "PACKAGE_TAMPERED"));
    }

    private Optional<AuditRecordDto> latestEvent(
            List<AuditRecordDto> audits,
            Set<String> eventTypes
    ) {
        return audits.stream()
                .filter(record -> eventTypes.contains(record.eventType()))
                .max(Comparator.comparing(AuditRecordDto::sequence));
    }

    private double rate(long numerator, long denominator) {
        return denominator == 0 ? 0.0 : (double) numerator / denominator;
    }

    private void audit(
            TransferEntity transfer,
            UserPrincipal principal,
            String eventType,
            AuditOutcome outcome,
            String detail
    ) {
        auditService.record(transfer.getCorrelationId(), eventType, actor(principal),
                "Transfer", transfer.getId(), outcome, detail,
                transfer.getPurpose(), transfer.getConsent().getId());
    }

    private AuditActorDto actor(UserPrincipal principal) {
        if (principal == null) {
            return AuditActorDto.system(null);
        }
        return new AuditActorDto(principal.id(), principal.email(), principal.role().name(),
                principal.organizationId());
    }

    private TransferResponse toTransfer(TransferEntity transfer) {
        PatientResponse patient = toPatient(transfer.getPatient());
        OrganizationResponse sender = toOrganization(transfer.getSenderOrganization());
        OrganizationResponse recipient = toOrganization(transfer.getRecipientOrganization());
        return new TransferResponse(
                transfer.getId(), transfer.getConsent().getId(), patient.id(), patient.displayName(), patient,
                sender.id(), sender.name(), sender, recipient.id(), recipient.name(), recipient,
                transfer.getPurpose(), transfer.getPurpose(), sortedScope(transfer.getResourceTypes()),
                transfer.getStatus(), transfer.getBundleHash(), transfer.getCorrelationId(),
                transfer.getExpiresAt(), transfer.getDeliveredAt(), transfer.getAccessedAt(),
                transfer.getVersion(), transfer.getCreatedAt(), transfer.getUpdatedAt());
    }

    private ConsentResponse toConsent(ConsentEntity consent) {
        PatientResponse patient = toPatient(consent.getPatient());
        OrganizationResponse requester = toOrganization(consent.getRequesterOrganization());
        OrganizationResponse recipient = toOrganization(consent.getRecipientOrganization());
        String transferId = transferRepository.findByConsentId(consent.getId())
                .map(TransferEntity::getId).orElse(null);
        return new ConsentResponse(
                consent.getId(), transferId, patient.id(), patient.displayName(), patient,
                requester.id(), requester.name(), requester.name(), requester,
                recipient.id(), recipient.name(), recipient,
                consent.getPurpose(), consent.getPurpose(), sortedScope(consent.getResourceTypes()),
                REQUESTED_ACTIONS, consent.getStatus(), consent.getEffectiveAt(), consent.getExpiresAt(),
                consent.getDataPeriodStart(), consent.getDataPeriodEnd(),
                consent.getDecisionAt(), consent.getVersion(), consent.getCreatedAt(), consent.getUpdatedAt());
    }

    private PatientResponse toPatient(PatientEntity patient) {
        OrganizationResponse organization = toOrganization(patient.getManagingOrganization());
        return new PatientResponse(patient.getId(), patient.getFhirPatientId(), patient.getDisplayName(),
                patient.getDateOfBirth(), organization.id(), organization.name(), organization,
                patient.isSynthetic(), patient.getCreatedAt());
    }

    private OrganizationResponse toOrganization(OrganizationEntity organization) {
        return new OrganizationResponse(organization.getId(), organization.getName(), organization.getName(),
                organization.getFhirIdentifier(), organization.isActive(), organization.getCreatedAt());
    }

    private AuditEventResponse toAuditEvent(AuditRecordDto record, TransferEntity transfer) {
        String actor = record.actor() == null ? null : firstNonBlank(record.actor().email(), record.actor().userId());
        return new AuditEventResponse(
                record.sequence(), record.sequence(), record.correlationId(), record.eventType(), actor,
                record.actor() == null ? null : record.actor().email(),
                record.actor() == null ? null : record.actor().role(),
                record.actor() == null ? null : record.actor().organizationId(),
                record.targetType(), record.targetId(), record.outcome(), record.detail(), record.detail(),
                record.fhirAuditEventJson(), record.previousHash(), record.recordHash(),
                record.createdAt(), record.createdAt(), record.createdAt(),
                transfer.getPurpose(), transfer.getPurpose().actReasonCode(),
                transfer.getPurpose().label(), "Consent/" + transfer.getConsent().getId());
    }

    private List<String> sortedScope(String commaDelimited) {
        return fhirService.parseResourceTypeScope(commaDelimited).stream().sorted().toList();
    }

    private JsonNode json(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Validated FHIR JSON could not be represented", exception);
        }
    }

    private String normalizeCorrelationId(String correlationId) {
        return correlationId == null || correlationId.isBlank()
                ? UUID.randomUUID().toString()
                : correlationId.strip();
    }

    private String safeFailureType(RuntimeException exception) {
        return exception.getClass().getSimpleName();
    }

    private String firstNonBlank(String first, String second) {
        return first != null && !first.isBlank() ? first : second;
    }

    private BadRequestApiException badRequest(String code, String message) {
        return new BadRequestApiException(code, message);
    }

    private ForbiddenApiException denied(String code, String message) {
        return new ForbiddenApiException(code, message);
    }

    private NotFoundApiException notFound(String code, String message) {
        return new NotFoundApiException(code, message);
    }

    private ConflictApiException conflict(String code, String message) {
        return new ConflictApiException(code, message);
    }

    private UnprocessableEntityApiException unprocessable(String code, String message) {
        return new UnprocessableEntityApiException(code, message, Map.of());
    }

    private record TransferReadinessEvidence(
            TransferEntity transfer,
            List<AuditRecordDto> audits
    ) {
        private TransferReadinessEvidence {
            audits = List.copyOf(audits);
        }
    }
}
