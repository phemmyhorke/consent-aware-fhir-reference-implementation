package com.syntheticexchange.service;

import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;
import org.hl7.fhir.r4.model.Base;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Consent;
import org.hl7.fhir.r4.model.DocumentReference;
import org.hl7.fhir.r4.model.DomainResource;
import org.hl7.fhir.r4.model.Encounter;
import org.hl7.fhir.r4.model.Identifier;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Organization;
import org.hl7.fhir.r4.model.Practitioner;
import org.hl7.fhir.r4.model.PractitionerRole;
import org.hl7.fhir.r4.model.Provenance;
import org.hl7.fhir.r4.model.Reference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class FhirServicesIntegrationTest {
    @Autowired
    private FhirService fhirService;

    @Autowired
    private SyntheticFhirFactory syntheticFhirFactory;

    private PatientEntity patient;
    private OrganizationEntity sender;
    private OrganizationEntity recipient;
    private ConsentEntity consent;

    @BeforeEach
    void setUpSyntheticExchange() {
        sender = organization("test-fhir-org-a", "Test Synthetic Facility A");
        recipient = organization("test-fhir-org-b", "Test Synthetic Facility B");

        patient = new PatientEntity();
        patient.setId("test-fhir-patient");
        patient.setFhirPatientId("test-fhir-patient");
        patient.setDisplayName("Test Synthetic Patient");
        patient.setDateOfBirth(LocalDate.of(1990, 1, 1));
        patient.setManagingOrganization(sender);
        patient.setSynthetic(true);

        consent = new ConsentEntity();
        consent.setId("test-fhir-consent");
        consent.setPatient(patient);
        consent.setRequesterOrganization(sender);
        consent.setRecipientOrganization(recipient);
        consent.setPurpose(PurposeOfUse.TREATMENT);
        consent.setResourceTypes("Patient,Encounter,Observation,Condition,Consent,DocumentReference,"
                + "Organization,Provenance,Practitioner,PractitionerRole");
        consent.setStatus(ConsentStatus.APPROVED);
        consent.setEffectiveAt(Instant.now().minusSeconds(60));
        consent.setExpiresAt(Instant.now().plusSeconds(3_600));
        consent.setDataPeriodStart(Instant.now().minusSeconds(31_536_000));
        consent.setDataPeriodEnd(Instant.now().minusSeconds(120));
        consent.setDecisionAt(Instant.now().minusSeconds(30));
        consent.setUpdatedAt(Instant.now().minusSeconds(30));
    }

    @Test
    void generatedSyntheticBundleIsValidR4AndWithinScope() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient,
                sender,
                recipient,
                consent,
                fhirService.syntheticSelectableResourceTypes()
        );

        String encoded = fhirService.encodeBundle(bundle);
        Bundle reparsed = fhirService.parseBundleStrict(encoded);
        FhirValidationResultDto result = fhirService.validateBundle(
                reparsed,
                fhirService.parseResourceTypeScope(consent.getResourceTypes())
        );

        assertTrue(result.valid(), () -> "Unexpected FHIR issues: "
                + result.issues().stream().map(issue -> issue.severity() + ":"
                + issue.code() + ":" + issue.message()).toList());
        assertEquals(0, result.issues().stream()
                .filter(issue -> "warning".equalsIgnoreCase(issue.severity()))
                .count(), () -> "Unexpected FHIR warnings: " + result.issues());
        assertEquals(0, result.issues().stream()
                .filter(issue -> "error".equalsIgnoreCase(issue.severity())
                        || "fatal".equalsIgnoreCase(issue.severity()))
                .count(), () -> "Unexpected FHIR errors: " + result.issues());
        assertTrue(result.resourceTypes().containsAll(
                Set.of("Patient", "Encounter", "Observation", "Condition", "Consent", "Provenance",
                        "Practitioner", "PractitionerRole", "Organization", "DocumentReference")
        ));
    }

    @ParameterizedTest
    @CsvSource({
            "TREATMENT,TREAT",
            "CARE_COORDINATION,COC",
            "PATIENT_REQUEST,PATRQT",
            "PAYMENT,HPAYMT",
            "HEALTHCARE_OPERATIONS,HOPERAT"
    })
    void mapsEveryTypedPurposeToItsExactHl7ActReasonCode(
            PurposeOfUse purpose,
            String expectedCode
    ) {
        consent.setPurpose(purpose);

        Consent generated = resource(
                syntheticFhirFactory.createTransferBundle(
                        patient, sender, recipient, consent,
                        fhirService.syntheticSelectableResourceTypes()),
                Consent.class
        );
        Coding purposeCoding = generated.getProvision().getPurposeFirstRep();

        assertEquals(PurposeOfUse.ACT_REASON_SYSTEM, purposeCoding.getSystem());
        assertEquals(expectedCode, purpose.actReasonCode());
        assertEquals(expectedCode, purposeCoding.getCode());
        assertEquals(purpose.label(), purposeCoding.getDisplay());
    }

    @Test
    void generatedConsentCarriesPatientDirectedPolicyActorsActionsPeriodsAndVerification() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );
        Consent generated = resource(bundle, Consent.class);

        assertEquals("Patient-Directed Electronic Information Exchange Consent",
                generated.getPolicyRule().getText());
        Coding policy = generated.getPolicyRule().getCodingFirstRep();
        assertEquals("https://synthetic.example/fhir/CodeSystem/consent-policy",
                policy.getSystem());
        assertEquals("patient-directed-exchange", policy.getCode());
        assertEquals("Patient-Directed Electronic Information Exchange Consent",
                policy.getDisplay());
        assertEquals("https://synthetic.example/policy/patient-directed-exchange",
                generated.getPolicyFirstRep().getUri());
        assertFalse(generated.getPolicyRule().getText().contains("HIPAA Authorization"));
        assertEquals("Patient/" + patient.getFhirPatientId(), generated.getPatient().getReference());
        assertEquals(Set.of("Patient/" + patient.getFhirPatientId()), generated.getPerformer().stream()
                .map(Reference::getReference)
                .collect(Collectors.toSet()));
        assertEquals(Set.of("Organization/" + sender.getId()),
                generated.getOrganization().stream()
                        .map(Reference::getReference)
                        .collect(Collectors.toSet()));
        assertEquals(Consent.ConsentProvisionType.PERMIT, generated.getProvision().getType());
        assertEquals(2, generated.getProvision().getActor().size());
        assertEquals(Set.of("Requesting provider", "Receiving provider"),
                generated.getProvision().getActor().stream()
                .map(actor -> actor.getRole().getText())
                .collect(Collectors.toSet()));
        assertEquals(Set.of(
                        "PractitionerRole/synthetic-practitioner-role-" + sender.getId(),
                        "PractitionerRole/synthetic-practitioner-role-" + recipient.getId()),
                generated.getProvision().getActor().stream()
                        .map(actor -> actor.getReference().getReference())
                        .collect(Collectors.toSet()));
        assertEquals(Set.of("disclose", "access"), generated.getProvision().getAction().stream()
                .map(action -> action.getCodingFirstRep().getCode())
                .collect(Collectors.toSet()));
        assertTrue(generated.getProvision().getAction().stream()
                .allMatch(action -> "http://terminology.hl7.org/CodeSystem/consentaction"
                        .equals(action.getCodingFirstRep().getSystem())));
        assertEquals(Date.from(consent.getEffectiveAt()), generated.getProvision().getPeriod().getStart());
        assertEquals(Date.from(consent.getExpiresAt()), generated.getProvision().getPeriod().getEnd());
        assertEquals(Date.from(consent.getDataPeriodStart()),
                generated.getProvision().getDataPeriod().getStart());
        assertEquals(Date.from(consent.getDataPeriodEnd()),
                generated.getProvision().getDataPeriod().getEnd());
        assertEquals(Set.of("Patient", "Encounter", "Observation", "Condition"),
                generated.getProvision().getClass_().stream()
                        .map(Coding::getCode)
                        .collect(Collectors.toSet()));
        assertEquals(PurposeOfUse.ACT_REASON_SYSTEM,
                generated.getProvision().getPurposeFirstRep().getSystem());
        assertEquals(consent.getPurpose().actReasonCode(),
                generated.getProvision().getPurposeFirstRep().getCode());
        assertTrue(generated.getVerificationFirstRep().getVerified());
        assertEquals("Patient/" + patient.getFhirPatientId(),
                generated.getVerificationFirstRep().getVerifiedWith().getReference());
        assertEquals(Date.from(consent.getDecisionAt()),
                generated.getVerificationFirstRep().getVerificationDate());

        DocumentReference source = resource(bundle, DocumentReference.class);
        assertEquals("DocumentReference/" + source.getIdElement().getIdPart(),
                generated.getSourceReference().getReference());
        assertEquals("https://synthetic.example/identifiers/consent-source",
                source.getMasterIdentifier().getSystem());
        assertEquals(consent.getId(), source.getMasterIdentifier().getValue());
        assertEquals("Patient/" + patient.getFhirPatientId(), source.getSubject().getReference());
        assertEquals("Patient/" + patient.getFhirPatientId(),
                source.getAuthorFirstRep().getReference());
        assertFalse(source.hasAuthenticator());
        assertEquals("Organization/" + sender.getId(), source.getCustodian().getReference());
        String sourceDecision = new String(
                source.getContentFirstRep().getAttachment().getData(), StandardCharsets.UTF_8);
        assertTrue(sourceDecision.contains("Requester: " + sender.getName()));
        assertTrue(sourceDecision.contains("Recipient: " + recipient.getName()));
        assertTrue(sourceDecision.contains("Purpose: TREATMENT (TREAT)"));
        assertTrue(sourceDecision.contains("Permitted actions: disclose, access"));
        assertTrue(sourceDecision.contains(
                "Resource scope: Condition, Encounter, Observation, Patient"));
        assertFalse(sourceDecision.contains("Resource scope: Consent"));
        assertTrue(sourceDecision.contains("Clinical data period:"));
        assertTrue(sourceDecision.contains("Consent effective period:"));
        assertTrue(sourceDecision.contains("Decision: APPROVED"));
        assertTrue(sourceDecision.contains("Verification time:"));

        assertEquals(2, resources(bundle, Organization.class).size());
        assertEquals(2, resources(bundle, Practitioner.class).size());
        assertEquals(2, resources(bundle, PractitionerRole.class).size());
        Encounter encounter = resource(bundle, Encounter.class);
        assertTrue(encounter.getParticipantFirstRep().getIndividual().getReference()
                .startsWith("PractitionerRole/"));
        Provenance provenance = resources(bundle, Provenance.class).stream()
                .filter(candidate -> candidate.getAgent().stream()
                        .allMatch(agent -> agent.getWho().getReference() != null
                                && agent.getWho().getReference().startsWith("PractitionerRole/")))
                .findFirst()
                .orElseThrow();
        assertEquals(Set.of(
                        "PractitionerRole/synthetic-practitioner-role-" + sender.getId(),
                        "PractitionerRole/synthetic-practitioner-role-" + recipient.getId()),
                provenance.getAgent().stream()
                        .map(agent -> agent.getWho().getReference())
                        .collect(Collectors.toSet()));
        assertEquals(Set.of(
                        "Organization/" + sender.getId(),
                        "Organization/" + recipient.getId()),
                provenance.getAgent().stream()
                        .map(agent -> agent.getOnBehalfOf().getReference())
                        .collect(Collectors.toSet()));
        assertTrue(provenance.getTarget().stream()
                .map(Reference::getReference)
                .anyMatch(("Consent/" + consent.getId())::equals));
        assertTrue(resources(bundle, Provenance.class).stream()
                .anyMatch(candidate -> candidate.getTarget().stream()
                        .map(Reference::getReference)
                        .anyMatch(("DocumentReference/" + source.getIdElement().getIdPart())::equals)));
        Provenance decisionProvenance = resources(bundle, Provenance.class).stream()
                .filter(candidate -> candidate.getEntity().stream()
                        .anyMatch(entity -> ("DocumentReference/"
                                + source.getIdElement().getIdPart())
                                .equals(entity.getWhat().getReference())))
                .findFirst()
                .orElseThrow();
        assertEquals(Date.from(consent.getDecisionAt()), decisionProvenance.getRecorded());
        assertEquals("Patient/" + patient.getFhirPatientId(),
                decisionProvenance.getAgentFirstRep().getWho().getReference());
        assertEquals(Provenance.ProvenanceEntityRole.SOURCE,
                decisionProvenance.getEntityFirstRep().getRole());
    }

    @Test
    void everyGeneratedReferenceResolvesWithinTheBundleOrUsesAnIdentifier() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );
        Set<String> available = bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .map(resource -> resource.fhirType() + "/" + resource.getIdElement().getIdPart())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> unresolved = references(bundle).stream()
                .filter(Reference::hasReference)
                .map(Reference::getReference)
                .filter(reference -> !reference.startsWith("#"))
                .filter(reference -> !available.contains(reference))
                .toList();

        assertTrue(unresolved.isEmpty(), () -> "Unresolved generated references: " + unresolved);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Observation", "Condition"})
    void optionalClinicalResourcesDoNotReferenceAnUnrequestedEncounter(String resourceType) {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                Set.of("Patient", resourceType)
        );
        Set<String> available = bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .map(resource -> resource.fhirType() + "/" + resource.getIdElement().getIdPart())
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<String> unresolved = references(bundle).stream()
                .filter(Reference::hasReference)
                .map(Reference::getReference)
                .filter(reference -> !reference.startsWith("#"))
                .filter(reference -> !available.contains(reference))
                .toList();

        assertFalse(available.stream().anyMatch(reference -> reference.startsWith("Encounter/")));
        assertTrue(unresolved.isEmpty(), () -> "Unresolved generated references: " + unresolved);
    }

    @Test
    void everyGeneratedDomainResourceHasSafeGeneratedXhtmlNarrative() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );

        assertTrue(bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .filter(DomainResource.class::isInstance)
                .map(DomainResource.class::cast)
                .allMatch(resource -> resource.hasText()
                        && resource.getText().getStatus() == org.hl7.fhir.r4.model.Narrative.NarrativeStatus.GENERATED
                        && resource.getText().hasDiv()
                        && "http://www.w3.org/1999/xhtml".equals(
                                resource.getText().getDiv().getAttribute("xmlns"))
                        && !resource.getText().getDiv().allText().isBlank()));
    }

    @Test
    void everyAdvertisedSyntheticSelectableTypeIsActuallyGenerated() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );

        assertTrue(fhirService.collectResourceTypes(bundle)
                .containsAll(fhirService.syntheticSelectableResourceTypes()));
        assertTrue(fhirService.resourceTypeCatalog().stream()
                .filter(item -> item.selectable())
                .allMatch(item -> fhirService.collectResourceTypes(bundle).contains(item.resourceType())));
        assertTrue(fhirService.resourceTypeCatalog().stream()
                .filter(item -> "Procedure".equals(item.resourceType()))
                .allMatch(item -> !item.selectable() && "PLANNED".equals(item.status())));
        assertTrue(fhirService.collectResourceTypes(bundle)
                .containsAll(fhirService.automaticExchangeResourceTypes()));
        assertEquals(11, fhirService.syntheticGeneratedResourceTypes().size());
        assertEquals(8, fhirService.additionalValidatedResourceTypes().size());
        assertEquals(19, fhirService.supportedResourceTypes().size());
        assertTrue(Collections.disjoint(
                fhirService.syntheticGeneratedResourceTypes(),
                fhirService.additionalValidatedResourceTypes()));
        assertTrue(fhirService.resourceTypeCatalog().stream()
                .filter(item -> Set.of("Organization", "DocumentReference")
                        .contains(item.resourceType()))
                .allMatch(item -> !item.selectable() && "SYSTEM_GENERATED".equals(item.status())));
    }

    @Test
    void syntheticPatientIdentifiersAreBoundWithoutRejectingOtherIdentifierReferences() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient, sender, recipient, consent,
                fhirService.syntheticSelectableResourceTypes()
        );
        Encounter encounter = resource(bundle, Encounter.class);
        encounter.setServiceProvider(new Reference().setIdentifier(new Identifier()
                .setSystem("urn:synthetic-exchange:organization")
                .setValue(sender.getId())));
        Observation observation = resource(bundle, Observation.class);
        observation.setSubject(new Reference()
                .setType("Patient")
                .setIdentifier(new Identifier()
                        .setSystem("urn:synthetic-exchange:patient")
                        .setValue(patient.getId())));

        syntheticFhirFactory.requireAuthorizedSyntheticBundle(bundle, patient);

        observation.getSubject().getIdentifier().setValue("different-synthetic-patient");
        FhirValidationException exception = assertThrows(
                FhirValidationException.class,
                () -> syntheticFhirFactory.requireAuthorizedSyntheticBundle(bundle, patient)
        );
        assertTrue(exception.getIssues().stream()
                .anyMatch(issue -> "patient-reference-mismatch".equals(issue.code())));
    }

    @Test
    void malformedJsonReturnsUnderstandableIssue() {
        FhirValidationResultDto result = fhirService.validateBundleJson("{not-valid-json");

        assertFalse(result.valid());
        assertTrue(result.issues().stream().anyMatch(issue -> "invalid-json".equals(issue.code())));
    }

    @Test
    void observationWithoutRequiredStatusIsRejected() {
        String missingStatusBundle = """
                {
                  "resourceType": "Bundle",
                  "type": "collection",
                  "entry": [
                    {
                      "resource": {
                        "resourceType": "Observation",
                        "id": "test-observation-without-status",
                        "code": {"text": "Synthetic observation"}
                      }
                    }
                  ]
                }
                """;

        FhirValidationResultDto result = fhirService.validateBundleJson(missingStatusBundle);

        assertFalse(result.valid());
        assertTrue(result.issues().stream().anyMatch(issue ->
                (issue.location() != null && issue.location().toLowerCase().contains("status"))
                        || (issue.message() != null && issue.message().toLowerCase().contains("status"))
        ));
    }

    @Test
    void resourceOutsideConsentScopeIsRejected() {
        Bundle bundle = syntheticFhirFactory.createTransferBundle(
                patient,
                sender,
                recipient,
                consent,
                Set.of("Patient", "Encounter", "Observation")
        );

        FhirValidationResultDto result = fhirService.validateBundle(
                bundle,
                Set.of("Patient", "Consent", "Provenance")
        );

        assertFalse(result.valid());
        assertTrue(result.issues().stream().anyMatch(issue ->
                "outside-approved-scope".equals(issue.code())
        ));
    }

    private OrganizationEntity organization(String id, String name) {
        OrganizationEntity organization = new OrganizationEntity();
        organization.setId(id);
        organization.setName(name);
        organization.setFhirIdentifier("urn:test:" + id);
        organization.setActive(true);
        return organization;
    }

    private <T> T resource(Bundle bundle, Class<T> resourceType) {
        return resources(bundle, resourceType).stream().findFirst()
                .orElseThrow(() -> new AssertionError("Missing " + resourceType.getSimpleName()));
    }

    private <T> java.util.List<T> resources(Bundle bundle, Class<T> resourceType) {
        return bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .filter(resourceType::isInstance)
                .map(resourceType::cast)
                .toList();
    }

    private List<Reference> references(Base root) {
        List<Reference> references = new java.util.ArrayList<>();
        Deque<Base> pending = new ArrayDeque<>();
        Set<Base> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.push(root);
        while (!pending.isEmpty()) {
            Base current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            if (current instanceof Reference reference) {
                references.add(reference);
            }
            current.children().stream()
                    .flatMap(property -> property.getValues().stream())
                    .filter(java.util.Objects::nonNull)
                    .forEach(pending::push);
        }
        return List.copyOf(references);
    }
}
