package com.syntheticexchange.service;

import ca.uhn.fhir.context.FhirContext;
import com.syntheticexchange.domain.AuditOutcome;
import com.syntheticexchange.domain.AuditRecordEntity;
import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.dto.fhir.AuditActorDto;
import com.syntheticexchange.dto.fhir.AuditChainVerificationDto;
import com.syntheticexchange.dto.fhir.AuditRecordDto;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;
import com.syntheticexchange.repository.AuditRecordRepository;
import org.hl7.fhir.r4.model.AuditEvent;
import org.hl7.fhir.r4.model.Bundle;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class AuditServiceIntegrationTest {
    private static final FhirContext FHIR_CONTEXT = FhirContext.forR4Cached();

    @Autowired
    private AuditService auditService;

    @Autowired
    private AuditRecordRepository auditRecordRepository;

    @Autowired
    private SyntheticFhirFactory syntheticFhirFactory;

    @Autowired
    private FhirService fhirService;

    private final List<Long> createdSequences = new ArrayList<>();

    @AfterEach
    void removeCreatedAuditTail() {
        createdSequences.stream()
                .sorted(Comparator.reverseOrder())
                .forEach(sequence -> auditRecordRepository.findById(sequence)
                        .ifPresent(auditRecordRepository::delete));
        auditRecordRepository.flush();
        createdSequences.clear();
    }

    @Test
    void recordCreatesSanitizedFhirAuditEventAndValidChain() {
        String suffix = UUID.randomUUID().toString();
        AuditRecordDto record = recordAndTrack(
                "test-audit-correlation-" + suffix,
                "TRANSFER_DELIVERED",
                AuditOutcome.SUCCESS,
                "Synthetic transfer completed; token=synthetic-sensitive-value",
                PurposeOfUse.CARE_COORDINATION,
                "test-consent-evidence"
        );

        assertNotNull(record.sequence());
        assertNotNull(record.recordHash());
        assertFalse(record.detail().contains("synthetic-sensitive-value"));
        assertFalse(record.fhirAuditEventJson().contains("synthetic-sensitive-value"));

        AuditEvent fhirAuditEvent = FHIR_CONTEXT.newJsonParser().parseResource(
                AuditEvent.class,
                record.fhirAuditEventJson()
        );
        assertEquals("AuditEvent", fhirAuditEvent.fhirType());
        assertEquals(AuditEvent.AuditEventOutcome._0, fhirAuditEvent.getOutcome());
        assertEquals("TRANSFER_DELIVERED", fhirAuditEvent.getEntityFirstRep().getName());
        assertEquals("Consent-Aware FHIR Exchange Prototype",
                fhirAuditEvent.getSource().getSite());
        assertFalse(fhirAuditEvent.getAgentFirstRep().getWho().hasReference());
        assertEquals("https://synthetic.example/identifiers/application-user",
                fhirAuditEvent.getAgentFirstRep().getWho().getIdentifier().getSystem());
        assertEquals("test-audit-user",
                fhirAuditEvent.getAgentFirstRep().getWho().getIdentifier().getValue());
        assertEquals("Organization/org-a",
                fhirAuditEvent.getSource().getObserver().getReference());
        assertEquals(PurposeOfUse.ACT_REASON_SYSTEM,
                fhirAuditEvent.getAgentFirstRep().getPurposeOfUseFirstRep()
                        .getCodingFirstRep().getSystem());
        assertEquals("COC", fhirAuditEvent.getAgentFirstRep().getPurposeOfUseFirstRep()
                .getCodingFirstRep().getCode());
        assertEquals("https://synthetic.example/identifiers/transfer",
                fhirAuditEvent.getEntityFirstRep().getWhat().getIdentifier().getSystem());
        assertEquals("test-audit-target",
                fhirAuditEvent.getEntityFirstRep().getWhat().getIdentifier().getValue());
        assertFalse(fhirAuditEvent.getEntity().get(1).getWhat().hasReference());
        assertEquals("https://synthetic.example/identifiers/consent",
                fhirAuditEvent.getEntity().get(1).getWhat().getIdentifier().getSystem());
        assertEquals("test-consent-evidence",
                fhirAuditEvent.getEntity().get(1).getWhat().getIdentifier().getValue());
        assertTrue(fhirAuditEvent.hasText());
        assertTrue(fhirAuditEvent.getText().hasDiv());
        assertFalse(record.fhirAuditEventJson().contains("Transfer/test-audit-target"));
        assertFalse(record.fhirAuditEventJson().contains("Practitioner/test-audit-user"));

        Bundle evidenceBundle = syntheticEvidenceBundle("test-consent-evidence");
        Set<String> resolvable = evidenceBundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .map(resource -> resource.fhirType() + "/" + resource.getIdElement().getIdPart())
                .collect(Collectors.toSet());
        assertTrue(resolvable.contains(fhirAuditEvent.getSource().getObserver().getReference()));
        assertTrue(fhirAuditEvent.getEntityFirstRep().getWhat().hasIdentifier());
        assertFalse(fhirAuditEvent.getEntityFirstRep().getWhat().hasReference());

        evidenceBundle.addEntry()
                .setFullUrl("https://synthetic.example/fhir/AuditEvent/"
                        + fhirAuditEvent.getIdElement().getIdPart())
                .setResource(fhirAuditEvent);
        FhirValidationResultDto validation = fhirService.validateBundle(evidenceBundle);
        assertTrue(validation.valid(), () -> "AuditEvent validation errors: " + validation.issues());
        assertEquals(0, validation.issues().stream()
                .filter(issue -> "warning".equalsIgnoreCase(issue.severity()))
                .count(), () -> "AuditEvent validation warnings: " + validation.issues());

        AuditChainVerificationDto verification = auditService.verifyChain();
        assertTrue(verification.valid());
        assertTrue(verification.recordsChecked() >= 1);
    }

    @Test
    void persistedAuditContentTamperingIsDetected() {
        String correlationId = "test-audit-chain-" + UUID.randomUUID();
        AuditRecordDto first = recordAndTrack(
                correlationId,
                "CONSENT_APPROVED",
                AuditOutcome.SUCCESS,
                "Synthetic consent approved",
                PurposeOfUse.TREATMENT,
                "test-consent-chain"
        );
        recordAndTrack(
                correlationId,
                "TRANSFER_ACCESSED",
                AuditOutcome.SUCCESS,
                "Synthetic transfer accessed",
                PurposeOfUse.TREATMENT,
                "test-consent-chain"
        );
        assertTrue(auditService.verifyChain().valid());

        AuditRecordEntity stored = auditRecordRepository.findById(first.sequence()).orElseThrow();
        stored.setDetail("tampered persisted audit detail");
        auditRecordRepository.saveAndFlush(stored);

        AuditChainVerificationDto verification = auditService.verifyChain();
        assertFalse(verification.valid());
        assertEquals(first.sequence(), verification.firstInvalidSequence());
    }

    @ParameterizedTest
    @CsvSource({
            "PATIENT,PAT",
            "SYSTEM_AUDITOR,ASSIGNED",
            "SYSTEM,ASSIGNED"
    })
    void nonFacilityAuditIdentityUsesStableIdentifiersAndValidRoleCoding(
            String actorRole,
            String expectedRoleCode
    ) {
        String actorId = "user-" + actorRole.toLowerCase(java.util.Locale.ROOT);
        AuditRecordDto record = auditService.record(
                "test-identifier-audit-" + UUID.randomUUID(),
                "CONSENT_APPROVED",
                new AuditActorDto(
                        actorId,
                        actorRole.toLowerCase(java.util.Locale.ROOT) + "@synthetic.example",
                        actorRole,
                        null
                ),
                "Transfer",
                "test-patient-transfer",
                AuditOutcome.SUCCESS,
                "Synthetic patient approved consent",
                PurposeOfUse.PATIENT_REQUEST,
                null
        );
        createdSequences.add(record.sequence());

        AuditEvent event = FHIR_CONTEXT.newJsonParser().parseResource(
                AuditEvent.class, record.fhirAuditEventJson());
        assertFalse(event.getAgentFirstRep().getWho().hasReference());
        assertEquals("https://synthetic.example/identifiers/application-user",
                event.getAgentFirstRep().getWho().getIdentifier().getSystem());
        assertEquals(actorId,
                event.getAgentFirstRep().getWho().getIdentifier().getValue());
        assertFalse(event.getSource().getObserver().hasReference());
        assertEquals("https://synthetic.example/identifiers/software",
                event.getSource().getObserver().getIdentifier().getSystem());
        assertEquals("PATRQT", event.getAgentFirstRep().getPurposeOfUseFirstRep()
                .getCodingFirstRep().getCode());
        assertEquals(expectedRoleCode, event.getAgentFirstRep().getRoleFirstRep()
                .getCodingFirstRep().getCode());
        assertFalse(record.fhirAuditEventJson().contains("Patient/" + actorId));

        Bundle auditBundle = new Bundle();
        auditBundle.setType(Bundle.BundleType.COLLECTION);
        auditBundle.addEntry()
                .setFullUrl("https://synthetic.example/fhir/AuditEvent/"
                        + event.getIdElement().getIdPart())
                .setResource(event);
        FhirValidationResultDto validation = fhirService.validateBundle(auditBundle);
        assertTrue(validation.valid(), () -> "AuditEvent validation errors: " + validation.issues());
        assertEquals(0, validation.issues().stream()
                .filter(issue -> "warning".equalsIgnoreCase(issue.severity()))
                .count(), () -> "AuditEvent validation warnings: " + validation.issues());
    }

    @Test
    void facilityAuditIdentityDistinguishesAuthenticatedUsersInTheSameOrganization() {
        String correlationId = "test-facility-identities-" + UUID.randomUUID();
        AuditRecordDto first = auditService.record(
                correlationId,
                "VIEWED",
                new AuditActorDto("facility-user-one", "one@synthetic.example",
                        "FACILITY_USER", "org-a"),
                "Transfer",
                "test-shared-organization-transfer",
                AuditOutcome.SUCCESS,
                "First authenticated facility user viewed the synthetic transfer",
                PurposeOfUse.TREATMENT,
                "test-consent-identity"
        );
        AuditRecordDto second = auditService.record(
                correlationId,
                "VIEWED",
                new AuditActorDto("facility-user-two", "two@synthetic.example",
                        "FACILITY_USER", "org-a"),
                "Transfer",
                "test-shared-organization-transfer",
                AuditOutcome.SUCCESS,
                "Second authenticated facility user viewed the synthetic transfer",
                PurposeOfUse.TREATMENT,
                "test-consent-identity"
        );
        createdSequences.add(first.sequence());
        createdSequences.add(second.sequence());

        AuditEvent firstEvent = FHIR_CONTEXT.newJsonParser().parseResource(
                AuditEvent.class, first.fhirAuditEventJson());
        AuditEvent secondEvent = FHIR_CONTEXT.newJsonParser().parseResource(
                AuditEvent.class, second.fhirAuditEventJson());

        assertEquals("facility-user-one",
                firstEvent.getAgentFirstRep().getWho().getIdentifier().getValue());
        assertEquals("facility-user-two",
                secondEvent.getAgentFirstRep().getWho().getIdentifier().getValue());
        assertEquals("Organization/org-a", firstEvent.getSource().getObserver().getReference());
        assertEquals("Organization/org-a", secondEvent.getSource().getObserver().getReference());
    }

    private AuditRecordDto recordAndTrack(
            String correlationId,
            String eventType,
            AuditOutcome outcome,
            String detail,
            PurposeOfUse purpose,
            String consentId
    ) {
        AuditRecordDto record = auditService.record(
                correlationId,
                eventType,
                new AuditActorDto(
                        "test-audit-user",
                        "test.audit@synthetic.example",
                        "FACILITY_USER",
                        "org-a"
                ),
                "Transfer",
                "test-audit-target",
                outcome,
                detail,
                purpose,
                consentId
        );
        createdSequences.add(record.sequence());
        return record;
    }

    private Bundle syntheticEvidenceBundle(String consentId) {
        OrganizationEntity sender = organization("org-a", "Synthetic Facility A");
        OrganizationEntity recipient = organization("org-b", "Synthetic Facility B");
        PatientEntity patient = new PatientEntity();
        patient.setId("audit-synthetic-patient");
        patient.setFhirPatientId("audit-synthetic-patient");
        patient.setDisplayName("Audit Synthetic Patient");
        patient.setDateOfBirth(LocalDate.of(1990, 1, 1));
        patient.setManagingOrganization(sender);
        patient.setSynthetic(true);

        Instant now = Instant.now();
        ConsentEntity consent = new ConsentEntity();
        consent.setId(consentId);
        consent.setPatient(patient);
        consent.setRequesterOrganization(sender);
        consent.setRecipientOrganization(recipient);
        consent.setPurpose(PurposeOfUse.CARE_COORDINATION);
        consent.setResourceTypes(String.join(",", fhirService.syntheticGeneratedResourceTypes()));
        consent.setStatus(ConsentStatus.APPROVED);
        consent.setEffectiveAt(now.minusSeconds(60));
        consent.setExpiresAt(now.plusSeconds(3_600));
        consent.setDataPeriodStart(now.minusSeconds(86_400));
        consent.setDataPeriodEnd(now.minusSeconds(120));
        consent.setDecisionAt(now.minusSeconds(30));
        consent.setUpdatedAt(now.minusSeconds(30));
        return syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );
    }

    private OrganizationEntity organization(String id, String name) {
        OrganizationEntity organization = new OrganizationEntity();
        organization.setId(id);
        organization.setName(name);
        organization.setFhirIdentifier("urn:synthetic:" + id);
        organization.setActive(true);
        return organization;
    }
}
