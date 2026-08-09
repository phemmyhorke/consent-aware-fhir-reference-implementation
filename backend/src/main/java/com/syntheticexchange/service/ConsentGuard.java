package com.syntheticexchange.service;

import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.TransferEntity;
import com.syntheticexchange.domain.TransferStatus;
import com.syntheticexchange.domain.UserRole;
import com.syntheticexchange.security.UserPrincipal;
import com.syntheticexchange.web.error.ForbiddenApiException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

@Service
public class ConsentGuard {
    public void requireDeliveryAllowed(
            TransferEntity transfer,
            UserPrincipal principal,
            Collection<String> payloadResourceTypes
    ) {
        requireFacilityPrincipal(principal);
        if (!principal.organizationId().equals(transfer.getSenderOrganization().getId())) {
            throw denied("DELIVERY_ORGANIZATION_MISMATCH",
                    "Only the sending organization can validate and deliver this transfer.");
        }
        requireActiveScopedConsent(transfer, payloadResourceTypes, Instant.now());
    }

    public void requireAccessAllowed(
            TransferEntity transfer,
            UserPrincipal principal,
            Collection<String> payloadResourceTypes
    ) {
        requireFacilityPrincipal(principal);
        if (!principal.organizationId().equals(transfer.getRecipientOrganization().getId())) {
            throw denied("ACCESS_ORGANIZATION_MISMATCH",
                    "This transfer is not addressed to the signed-in organization.");
        }
        requireActiveScopedConsent(transfer, payloadResourceTypes, Instant.now());
    }

    public void requirePatientOwner(ConsentEntity consent, UserPrincipal principal) {
        if (principal == null || principal.role() != UserRole.PATIENT || principal.patientId() == null) {
            throw denied("PATIENT_ROLE_REQUIRED", "Only the patient can make this consent decision.");
        }
        if (!principal.patientId().equals(consent.getPatient().getId())) {
            throw denied("CONSENT_PATIENT_MISMATCH", "This consent does not belong to the signed-in patient.");
        }
    }

    private void requireActiveScopedConsent(
            TransferEntity transfer,
            Collection<String> payloadResourceTypes,
            Instant now
    ) {
        ConsentEntity consent = transfer.getConsent();
        if (consent == null) {
            throw denied("CONSENT_MISSING", "An enforceable consent record is required for this transfer.");
        }

        if (isExpired(transfer, consent, now)) {
            consent.setStatus(ConsentStatus.EXPIRED);
            consent.setUpdatedAt(now);
            transfer.setStatus(TransferStatus.EXPIRED);
            transfer.setUpdatedAt(now);
            throw denied("CONSENT_EXPIRED", "Consent has expired and this transfer is no longer available.");
        }

        if (consent.getStatus() == ConsentStatus.REVOKED) {
            transfer.setStatus(TransferStatus.REVOKED);
            transfer.setUpdatedAt(now);
            throw denied("CONSENT_REVOKED", "Consent was revoked and access to this transfer is blocked.");
        }
        if (consent.getStatus() == ConsentStatus.DENIED) {
            transfer.setStatus(TransferStatus.DENIED);
            transfer.setUpdatedAt(now);
            throw denied("CONSENT_DENIED", "The patient denied consent for this transfer.");
        }
        if (consent.getStatus() == ConsentStatus.PENDING) {
            transfer.setStatus(TransferStatus.CONSENT_PENDING);
            transfer.setUpdatedAt(now);
            throw denied("CONSENT_PENDING", "Patient approval is required before this transfer can proceed.");
        }
        if (consent.getStatus() != ConsentStatus.APPROVED) {
            throw denied("CONSENT_NOT_ACTIVE", "An active approved consent is required for this transfer.");
        }
        if (consent.getEffectiveAt() == null || consent.getEffectiveAt().isAfter(now)) {
            throw denied("CONSENT_NOT_EFFECTIVE", "Consent is not yet effective.");
        }

        requireBoundObjectsMatch(transfer, consent);
        requirePurposeInScope(transfer, consent);
        requireResourceTypesInScope(parseScope(transfer.getResourceTypes()), parseScope(consent.getResourceTypes()));
        Set<String> payloadScope = normalize(payloadResourceTypes);
        if (!payloadScope.isEmpty()) {
            requireResourceTypesInScope(payloadScope, parseScope(consent.getResourceTypes()));
        }
    }

    private boolean isExpired(TransferEntity transfer, ConsentEntity consent, Instant now) {
        return consent.getExpiresAt() == null
                || !consent.getExpiresAt().isAfter(now)
                || transfer.getExpiresAt() == null
                || !transfer.getExpiresAt().isAfter(now);
    }

    private void requireBoundObjectsMatch(TransferEntity transfer, ConsentEntity consent) {
        boolean matches = transfer.getPatient().getId().equals(consent.getPatient().getId())
                && transfer.getSenderOrganization().getId().equals(consent.getRequesterOrganization().getId())
                && transfer.getRecipientOrganization().getId().equals(consent.getRecipientOrganization().getId());
        if (!matches) {
            throw denied("CONSENT_OBJECT_MISMATCH",
                    "Consent is not bound to this patient and organization exchange.");
        }
    }

    private void requirePurposeInScope(TransferEntity transfer, ConsentEntity consent) {
        if (transfer.getPurpose() == null || transfer.getPurpose() != consent.getPurpose()) {
            throw denied("PURPOSE_OUTSIDE_CONSENT", "The transfer purpose is outside the approved consent scope.");
        }
    }

    private void requireResourceTypesInScope(Set<String> requested, Set<String> approved) {
        if (requested.isEmpty() || !approved.containsAll(requested)) {
            throw denied("RESOURCE_SCOPE_DENIED",
                    "One or more FHIR resource types are outside the approved consent scope.");
        }
    }

    private void requireFacilityPrincipal(UserPrincipal principal) {
        if (principal == null || principal.role() != UserRole.FACILITY_USER || principal.organizationId() == null) {
            throw denied("FACILITY_ROLE_REQUIRED", "A facility identity is required for this operation.");
        }
    }

    private Set<String> parseScope(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        return normalize(Arrays.asList(value.split(",")));
    }

    private Set<String> normalize(Collection<String> values) {
        if (values == null || values.isEmpty()) {
            return Set.of();
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                normalized.add(value.strip().toLowerCase(Locale.ROOT));
            }
        }
        return Set.copyOf(normalized);
    }

    private ForbiddenApiException denied(String code, String message) {
        return new ForbiddenApiException(code, message);
    }
}
