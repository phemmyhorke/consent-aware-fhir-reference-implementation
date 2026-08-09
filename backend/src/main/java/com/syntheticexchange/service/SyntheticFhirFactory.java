package com.syntheticexchange.service;

import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentAction;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.dto.fhir.FhirIssueDto;
import org.hl7.fhir.r4.model.Base;
import org.hl7.fhir.r4.model.Attachment;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.CodeableConcept;
import org.hl7.fhir.r4.model.Coding;
import org.hl7.fhir.r4.model.Consent;
import org.hl7.fhir.r4.model.Condition;
import org.hl7.fhir.r4.model.DocumentReference;
import org.hl7.fhir.r4.model.DomainResource;
import org.hl7.fhir.r4.model.Encounter;
import org.hl7.fhir.r4.model.Enumerations;
import org.hl7.fhir.r4.model.Meta;
import org.hl7.fhir.r4.model.Narrative;
import org.hl7.fhir.r4.model.Observation;
import org.hl7.fhir.r4.model.Organization;
import org.hl7.fhir.r4.model.Patient;
import org.hl7.fhir.r4.model.Period;
import org.hl7.fhir.r4.model.Practitioner;
import org.hl7.fhir.r4.model.PractitionerRole;
import org.hl7.fhir.r4.model.Provenance;
import org.hl7.fhir.r4.model.Quantity;
import org.hl7.fhir.r4.model.Reference;
import org.hl7.fhir.r4.model.Resource;
import org.hl7.fhir.utilities.xhtml.NodeType;
import org.hl7.fhir.utilities.xhtml.XhtmlNode;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class SyntheticFhirFactory {
    private static final String SYNTHETIC_TAG_SYSTEM = "https://synthetic.example/fhir/tags";
    private static final String SYNTHETIC_TAG_CODE = "synthetic-data";
    private static final String SYNTHETIC_PATIENT_IDENTIFIER_SYSTEM =
            "urn:synthetic-exchange:patient";
    private static final String FHIR_BASE = "https://synthetic.example/fhir/";
    private static final String CONSENT_POLICY_SYSTEM =
            "https://synthetic.example/fhir/CodeSystem/consent-policy";
    private static final String PATIENT_DIRECTED_POLICY_URI =
            "https://synthetic.example/policy/patient-directed-exchange";
    private static final String CONSENT_SOURCE_IDENTIFIER_SYSTEM =
            "https://synthetic.example/identifiers/consent-source";
    private final FhirService fhirService;

    public SyntheticFhirFactory(FhirService fhirService) {
        this.fhirService = fhirService;
    }

    public Bundle createTransferBundle(
            PatientEntity patient,
            OrganizationEntity sender,
            OrganizationEntity recipient,
            ConsentEntity approvedConsent,
            Collection<String> requestedResourceTypes
    ) {
        Objects.requireNonNull(patient, "patient is required");
        Objects.requireNonNull(sender, "sender is required");
        Objects.requireNonNull(recipient, "recipient is required");
        Objects.requireNonNull(approvedConsent, "approvedConsent is required");
        if (!patient.isSynthetic()) {
            throw new IllegalArgumentException("Only synthetic patient data may be generated");
        }

        Set<String> requested = requestedResourceTypes == null
                ? Set.of()
                : fhirService.normalizeResourceTypes(requestedResourceTypes);
        if (requested.isEmpty()) {
            requested = Set.of("Patient", "Encounter", "Observation", "Condition");
        }
        Instant now = Instant.now();
        String suffix = UUID.randomUUID().toString();
        Bundle bundle = new Bundle();
        bundle.setId("synthetic-bundle-" + suffix);
        bundle.setType(Bundle.BundleType.COLLECTION);
        bundle.setTimestamp(Date.from(now));
        tagSynthetic(bundle);

        addProviderResources(bundle, sender, recipient);
        Patient fhirPatient = createPatient(patient);
        boolean includeEncounterReference = requested.contains("Encounter");
        Encounter encounter = createEncounter(patient, sender, suffix, now);
        Observation observation = createObservation(
                patient, sender, encounter, includeEncounterReference, suffix, now);
        Condition condition = createCondition(
                patient, encounter, includeEncounterReference, suffix, now);

        // The patient is the mandatory subject anchor. Every selectable synthetic type is emitted
        // when requested; exchange policy and provider evidence is appended below.
        addEntry(bundle, fhirPatient);
        if (requested.contains("Encounter")) {
            addEntry(bundle, encounter);
        }
        if (requested.contains("Observation")) {
            addEntry(bundle, observation);
        }
        if (requested.contains("Condition")) {
            addEntry(bundle, condition);
        }

        // Consent and Provenance travel with every generated exchange as policy and lineage evidence.
        addApprovedConsent(bundle, approvedConsent);
        addExchangeProvenance(bundle, sender, recipient);
        return bundle;
    }

    public Bundle addApprovedConsent(Bundle bundle, ConsentEntity approvedConsent) {
        Objects.requireNonNull(bundle, "bundle is required");
        requireCurrentlyApproved(approvedConsent);

        addProviderResources(
                bundle,
                approvedConsent.getRequesterOrganization(),
                approvedConsent.getRecipientOrganization()
        );
        addEntryIfAbsent(bundle, createConsentSource(approvedConsent));
        addEntryIfAbsent(bundle, createConsent(approvedConsent));
        addEntryIfAbsent(bundle, createConsentDecisionProvenance(approvedConsent));
        return bundle;
    }

    /**
     * Enforces the explicit synthetic-data boundary used by uploaded demonstration Bundles.
     * The Bundle and every supplied resource must carry the same tag emitted by this factory.
     */
    public void requireSyntheticLabels(Bundle bundle) {
        Objects.requireNonNull(bundle, "bundle is required");
        List<FhirIssueDto> issues = new ArrayList<>();
        Set<Resource> topLevelResources = Collections.newSetFromMap(new IdentityHashMap<>());
        if (!hasSyntheticTag(bundle)) {
            issues.add(issue(
                    "synthetic-tag-required",
                    "Bundle.meta.tag",
                    "Uploaded Bundles must be labeled as synthetic demonstration data."
            ));
        }

        for (int index = 0; index < bundle.getEntry().size(); index++) {
            Resource resource = bundle.getEntry().get(index).getResource();
            if (resource == null) {
                continue;
            }
            topLevelResources.add(resource);
            if (!hasSyntheticTag(resource)) {
                issues.add(issue(
                        "synthetic-tag-required",
                        "Bundle.entry[" + index + "].resource.meta.tag",
                        resource.fhirType() + " must be labeled as synthetic demonstration data."
                ));
            }
        }
        walk(bundle, base -> {
            if (base instanceof Resource resource
                    && resource != bundle
                    && !topLevelResources.contains(resource)
                    && !hasSyntheticTag(resource)) {
                issues.add(issue(
                        "synthetic-tag-required",
                        "Bundle.entry.resource.contained.meta.tag",
                        resource.fhirType() + " must be labeled as synthetic demonstration data."
                ));
            }
        });

        if (!issues.isEmpty()) {
            throw new FhirValidationException("FHIR Bundle is outside the synthetic-data boundary", issues);
        }
    }

    /**
     * Applies the synthetic labels check and binds every Patient resource/reference in an uploaded
     * Bundle to the patient already authorized by the transfer and its approved consent.
     */
    public void requireAuthorizedSyntheticBundle(Bundle bundle, PatientEntity authorizedPatient) {
        Objects.requireNonNull(authorizedPatient, "authorizedPatient is required");
        requireSyntheticLabels(bundle);
        if (!authorizedPatient.isSynthetic()) {
            throw new FhirValidationException(
                    "Only synthetic patient data may be uploaded",
                    List.of(issue(
                            "synthetic-patient-required",
                            "Bundle.entry.resource",
                            "The authorized transfer patient must be synthetic."
                    ))
            );
        }

        String authorizedPatientId = authorizedPatient.getFhirPatientId();
        Set<String> authorizedPatientReferences = new LinkedHashSet<>();
        authorizedPatientReferences.add("Patient/" + authorizedPatientId);
        Set<Patient> topLevelPatients = Collections.newSetFromMap(new IdentityHashMap<>());
        List<FhirIssueDto> issues = new ArrayList<>();
        int patientResourceCount = 0;

        for (int index = 0; index < bundle.getEntry().size(); index++) {
            Bundle.BundleEntryComponent entry = bundle.getEntry().get(index);
            if (!(entry.getResource() instanceof Patient patient)) {
                continue;
            }
            topLevelPatients.add(patient);
            patientResourceCount++;
            String actualPatientId = patient.getIdElement().getIdPart();
            if (!authorizedPatientId.equals(actualPatientId)) {
                issues.add(issue(
                        "patient-scope-mismatch",
                        "Bundle.entry[" + index + "].resource.id",
                        "Every Patient resource must match the patient authorized for this transfer."
                ));
            } else if (entry.hasFullUrl()) {
                authorizedPatientReferences.add(entry.getFullUrl());
            }
        }

        if (patientResourceCount == 0) {
            issues.add(issue(
                    "authorized-patient-required",
                    "Bundle.entry.resource",
                    "The Bundle must contain the synthetic Patient authorized for this transfer."
            ));
        } else if (patientResourceCount > 1) {
            issues.add(issue(
                    "authorized-patient-ambiguous",
                    "Bundle.entry.resource",
                    "The Bundle must contain exactly one Patient resource."
            ));
        }

        walk(bundle, base -> {
            if (base instanceof Patient patient
                    && !topLevelPatients.contains(patient)
                    && !authorizedPatientId.equals(patient.getIdElement().getIdPart())) {
                issues.add(issue(
                        "patient-scope-mismatch",
                        "Bundle.entry.resource",
                        "Contained Patient resources must match the patient authorized for this transfer."
                ));
            }
            if (base instanceof Reference reference
                    && isPatientReference(reference, authorizedPatientReferences)) {
                if (!isAuthorizedPatientReference(
                        reference,
                        authorizedPatient,
                        authorizedPatientReferences)) {
                    issues.add(issue(
                            "patient-reference-mismatch",
                            "Bundle.entry.resource.reference",
                            "Every Patient reference must resolve to the patient authorized for this transfer."
                    ));
                }
            }
        });

        if (!issues.isEmpty()) {
            throw new FhirValidationException("FHIR Bundle is outside the authorized patient scope", issues);
        }
    }

    public Bundle addExchangeProvenance(
            Bundle bundle,
            OrganizationEntity sender,
            OrganizationEntity recipient
    ) {
        Objects.requireNonNull(bundle, "bundle is required");
        Objects.requireNonNull(sender, "sender is required");
        Objects.requireNonNull(recipient, "recipient is required");
        addProviderResources(bundle, sender, recipient);
        String suffix = UUID.randomUUID().toString();
        addEntry(bundle, createProvenance(bundle, sender, recipient, suffix, Instant.now()));
        return bundle;
    }

    private Patient createPatient(PatientEntity patient) {
        Patient result = new Patient();
        result.setId(patient.getFhirPatientId());
        result.addIdentifier()
                .setSystem("urn:synthetic-exchange:patient")
                .setValue(patient.getId());
        result.addName()
                .setUse(org.hl7.fhir.r4.model.HumanName.NameUse.OFFICIAL)
                .setText(patient.getDisplayName());
        result.setBirthDate(Date.from(patient.getDateOfBirth()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()));
        result.setGender(org.hl7.fhir.r4.model.Enumerations.AdministrativeGender.UNKNOWN);
        result.setManagingOrganization(new Reference(
                "Organization/" + patient.getManagingOrganization().getId()
        ).setDisplay(patient.getManagingOrganization().getName()));
        tagSynthetic(result);
        setNarrative(result, "Synthetic patient: " + patient.getDisplayName()
                + ". Managing organization: " + patient.getManagingOrganization().getName() + ".");
        return result;
    }

    private Encounter createEncounter(
            PatientEntity patient,
            OrganizationEntity sender,
            String suffix,
            Instant now
    ) {
        Encounter result = new Encounter();
        result.setId("synthetic-encounter-" + suffix);
        result.setStatus(Encounter.EncounterStatus.FINISHED);
        result.setClass_(new Coding(
                "http://terminology.hl7.org/CodeSystem/v3-ActCode",
                "AMB",
                "ambulatory"
        ));
        result.setSubject(new Reference("Patient/" + patient.getFhirPatientId())
                .setDisplay(patient.getDisplayName()));
        result.setServiceProvider(new Reference("Organization/" + sender.getId())
                .setDisplay(sender.getName()));
        result.setPeriod(new Period()
                .setStart(Date.from(now.minusSeconds(3_600)))
                .setEnd(Date.from(now)));
        result.addParticipant()
                .addType(new CodeableConcept().addCoding(new Coding(
                        "http://terminology.hl7.org/CodeSystem/v3-ParticipationType",
                        "PPRF",
                        "Primary performer"
                )))
                .setIndividual(new Reference(practitionerRoleReference(sender))
                        .setDisplay(sender.getName() + " Synthetic Exchange Clinician"));
        result.addType(new CodeableConcept().addCoding(new Coding(
                "http://snomed.info/sct",
                "185349003",
                "Encounter for check up"
        )));
        tagSynthetic(result);
        setNarrative(result, "Completed synthetic ambulatory encounter for "
                + patient.getDisplayName() + " at " + sender.getName() + ".");
        return result;
    }

    private Condition createCondition(
            PatientEntity patient,
            Encounter encounter,
            boolean includeEncounterReference,
            String suffix,
            Instant now
    ) {
        Condition result = new Condition();
        result.setId("synthetic-condition-" + suffix);
        result.setClinicalStatus(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/condition-clinical",
                "active",
                "Active"
        )));
        result.setVerificationStatus(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/condition-ver-status",
                "confirmed",
                "Confirmed"
        )));
        result.addCategory(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/condition-category",
                "encounter-diagnosis",
                "Encounter Diagnosis"
        )));
        result.setCode(new CodeableConcept().addCoding(new Coding(
                "http://snomed.info/sct",
                "38341003",
                "Hypertensive disorder"
        )));
        result.setSubject(new Reference("Patient/" + patient.getFhirPatientId())
                .setDisplay(patient.getDisplayName()));
        if (includeEncounterReference) {
            result.setEncounter(new Reference("Encounter/" + encounter.getIdElement().getIdPart()));
        }
        result.setRecordedDate(Date.from(now));
        tagSynthetic(result);
        setNarrative(result, "Synthetic active condition recorded for "
                + patient.getDisplayName() + ".");
        return result;
    }

    private void addProviderResources(
            Bundle bundle,
            OrganizationEntity sender,
            OrganizationEntity recipient
    ) {
        addEntryIfAbsent(bundle, createOrganization(sender));
        addEntryIfAbsent(bundle, createOrganization(recipient));
        addEntryIfAbsent(bundle, createPractitioner(sender));
        addEntryIfAbsent(bundle, createPractitionerRole(sender));
        addEntryIfAbsent(bundle, createPractitioner(recipient));
        addEntryIfAbsent(bundle, createPractitionerRole(recipient));
    }

    private Organization createOrganization(OrganizationEntity source) {
        Organization organization = new Organization();
        organization.setId(source.getId());
        organization.setActive(source.isActive());
        organization.setName(source.getName());
        organization.addIdentifier()
                .setSystem("urn:synthetic-exchange:organization")
                .setValue(source.getFhirIdentifier());
        tagSynthetic(organization);
        setNarrative(organization, "Synthetic exchange organization: " + source.getName() + ".");
        return organization;
    }

    private Practitioner createPractitioner(OrganizationEntity organization) {
        Practitioner practitioner = new Practitioner();
        practitioner.setId(practitionerId(organization));
        practitioner.setActive(true);
        practitioner.addIdentifier()
                .setSystem("urn:synthetic-exchange:practitioner")
                .setValue(organization.getId() + "-exchange-clinician");
        practitioner.addName()
                .setUse(org.hl7.fhir.r4.model.HumanName.NameUse.OFFICIAL)
                .setText(organization.getName() + " Synthetic Exchange Clinician");
        tagSynthetic(practitioner);
        setNarrative(practitioner, "Synthetic exchange clinician for "
                + organization.getName() + ".");
        return practitioner;
    }

    private PractitionerRole createPractitionerRole(OrganizationEntity organization) {
        PractitionerRole role = new PractitionerRole();
        role.setId(practitionerRoleId(organization));
        role.setActive(true);
        role.setPractitioner(new Reference("Practitioner/" + practitionerId(organization))
                .setDisplay(organization.getName() + " Synthetic Exchange Clinician"));
        role.setOrganization(new Reference("Organization/" + organization.getId())
                .setDisplay(organization.getName()));
        role.addCode(new CodeableConcept().setText("Synthetic exchange clinician"));
        tagSynthetic(role);
        setNarrative(role, "Synthetic exchange clinician role at "
                + organization.getName() + ".");
        return role;
    }

    private Observation createObservation(
            PatientEntity patient,
            OrganizationEntity sender,
            Encounter encounter,
            boolean includeEncounterReference,
            String suffix,
            Instant now
    ) {
        Observation result = new Observation();
        result.setId("synthetic-observation-" + suffix);
        result.setStatus(Observation.ObservationStatus.FINAL);
        result.addCategory(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/observation-category",
                "vital-signs",
                "Vital Signs"
        )));
        result.setCode(new CodeableConcept().setText("Systolic blood pressure"));
        result.setSubject(new Reference("Patient/" + patient.getFhirPatientId())
                .setDisplay(patient.getDisplayName()));
        if (includeEncounterReference) {
            result.setEncounter(new Reference("Encounter/" + encounter.getIdElement().getIdPart()));
        }
        result.addPerformer(new Reference(practitionerRoleReference(sender))
                .setDisplay(sender.getName() + " Synthetic Exchange Clinician"));
        result.setEffective(new org.hl7.fhir.r4.model.DateTimeType(Date.from(now)));
        result.setValue(new Quantity()
                .setValue(120)
                .setUnit("mmHg")
                .setSystem("http://unitsofmeasure.org")
                .setCode("mm[Hg]"));
        result.setIssued(Date.from(now));
        tagSynthetic(result);
        setNarrative(result, "Synthetic systolic blood pressure observation: 120 mmHg for "
                + patient.getDisplayName() + ".");
        return result;
    }

    private DocumentReference createConsentSource(ConsentEntity approvedConsent) {
        Instant verificationTime = consentVerificationTime(approvedConsent);
        String sourceId = consentSourceId(approvedConsent);
        DocumentReference source = new DocumentReference();
        source.setId(sourceId);
        source.setMasterIdentifier(new org.hl7.fhir.r4.model.Identifier()
                .setSystem(CONSENT_SOURCE_IDENTIFIER_SYSTEM)
                .setValue(approvedConsent.getId()));
        source.setStatus(Enumerations.DocumentReferenceStatus.CURRENT);
        source.setDocStatus(DocumentReference.ReferredDocumentStatus.FINAL);
        source.setType(new CodeableConcept()
                .setText("Patient-Directed Electronic Information Exchange Consent"));
        source.addCategory(new CodeableConcept().setText("Consent decision record"));
        source.setSubject(patientReference(approvedConsent));
        source.setDate(Date.from(verificationTime));
        source.addAuthor(patientReference(approvedConsent));
        source.setCustodian(organizationReference(approvedConsent.getRequesterOrganization()));
        source.setDescription("Synthetic record of the patient's scoped exchange consent decision.");
        source.getContext().setPeriod(new Period()
                .setStart(Date.from(approvedConsent.getDataPeriodStart()))
                .setEnd(Date.from(approvedConsent.getDataPeriodEnd())));
        source.getContext().addEvent(new CodeableConcept().addCoding(new Coding(
                PurposeOfUse.ACT_REASON_SYSTEM,
                approvedConsent.getPurpose().actReasonCode(),
                approvedConsent.getPurpose().label()
        )));

        byte[] decisionRecord = consentDecisionRecord(approvedConsent, verificationTime)
                .getBytes(StandardCharsets.UTF_8);
        source.addContent().setAttachment(new Attachment()
                .setContentType("text/plain")
                .setLanguage("en")
                .setTitle("Patient-Directed Electronic Information Exchange Consent")
                .setCreation(Date.from(verificationTime))
                .setSize(decisionRecord.length)
                .setData(decisionRecord));
        tagSynthetic(source);
        setNarrative(source, "Synthetic consent decision source for "
                + approvedConsent.getPatient().getDisplayName() + ": approved "
                + approvedConsent.getPurpose().label() + " exchange from "
                + approvedConsent.getRequesterOrganization().getName() + " to "
                + approvedConsent.getRecipientOrganization().getName() + ".");
        return source;
    }

    private Consent createConsent(ConsentEntity approvedConsent) {
        Consent result = new Consent();
        result.setId(approvedConsent.getId());
        result.setStatus(Consent.ConsentState.ACTIVE);
        result.setScope(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/consentscope",
                "patient-privacy",
                "Privacy Consent"
        )));
        result.addCategory(new CodeableConcept().addCoding(new Coding(
                "http://loinc.org",
                "59284-0",
                "Patient Consent"
        )).setText("Patient consent"));
        result.setPolicyRule(new CodeableConcept().addCoding(new Coding(
                CONSENT_POLICY_SYSTEM,
                "patient-directed-exchange",
                "Patient-Directed Electronic Information Exchange Consent"
        )).setText("Patient-Directed Electronic Information Exchange Consent"));
        result.addPolicy().setUri(PATIENT_DIRECTED_POLICY_URI);
        result.setPatient(new Reference(
                "Patient/" + approvedConsent.getPatient().getFhirPatientId()
        ).setDisplay(approvedConsent.getPatient().getDisplayName()));
        result.setDateTime(Date.from(approvedConsent.getDecisionAt() == null
                ? approvedConsent.getUpdatedAt()
                : approvedConsent.getDecisionAt()));
        result.addPerformer(new Reference(
                "Patient/" + approvedConsent.getPatient().getFhirPatientId()
        ));
        // The requesting organization maintains the patient decision record and is the sole
        // custodian represented in Consent.organization. Requester/recipient participation is
        // expressed separately and precisely under Consent.provision.actor.
        result.addOrganization(new Reference(
                "Organization/" + approvedConsent.getRequesterOrganization().getId()
        ).setDisplay(approvedConsent.getRequesterOrganization().getName()));
        result.setSource(new Reference(
                "DocumentReference/" + consentSourceId(approvedConsent)
        ).setDisplay("Synthetic patient consent decision source"));

        Consent.ProvisionComponent provision = result.getProvision();
        provision.setType(Consent.ConsentProvisionType.PERMIT);
        provision.setPeriod(new Period()
                .setStart(Date.from(approvedConsent.getEffectiveAt()))
                .setEnd(Date.from(approvedConsent.getExpiresAt())));
        provision.setDataPeriod(new Period()
                .setStart(Date.from(approvedConsent.getDataPeriodStart()))
                .setEnd(Date.from(approvedConsent.getDataPeriodEnd())));
        provision.addPurpose(new Coding(
                PurposeOfUse.ACT_REASON_SYSTEM,
                approvedConsent.getPurpose().actReasonCode(),
                approvedConsent.getPurpose().label()
        ));
        provision.addActor()
                .setRole(new CodeableConcept().addCoding(new Coding(
                        "http://terminology.hl7.org/CodeSystem/v3-RoleClass",
                        "PROV",
                        "healthcare provider"
                )).setText("Requesting provider"))
                .setReference(new Reference(practitionerRoleReference(
                        approvedConsent.getRequesterOrganization()))
                        .setDisplay(approvedConsent.getRequesterOrganization().getName()));
        provision.addActor()
                .setRole(new CodeableConcept().addCoding(new Coding(
                        "http://terminology.hl7.org/CodeSystem/v3-RoleClass",
                        "PROV",
                        "healthcare provider"
                )).setText("Receiving provider"))
                .setReference(new Reference(practitionerRoleReference(
                        approvedConsent.getRecipientOrganization()))
                        .setDisplay(approvedConsent.getRecipientOrganization().getName()));
        for (ConsentAction action : ConsentAction.values()) {
            provision.addAction(new CodeableConcept().addCoding(new Coding(
                    ConsentAction.FHIR_SYSTEM,
                    action.fhirCode(),
                    action.label()
            )));
        }
        for (String resourceType : patientAuthorizedResourceTypes(approvedConsent)) {
            provision.addClass_(new Coding(
                    "http://hl7.org/fhir/resource-types",
                    resourceType,
                    resourceType
                ));
        }
        Instant verificationDate = approvedConsent.getDecisionAt() == null
                ? approvedConsent.getUpdatedAt()
                : approvedConsent.getDecisionAt();
        result.addVerification()
                .setVerified(true)
                .setVerifiedWith(new Reference(
                        "Patient/" + approvedConsent.getPatient().getFhirPatientId())
                        .setDisplay(approvedConsent.getPatient().getDisplayName()))
                .setVerificationDate(Date.from(verificationDate));
        tagSynthetic(result);
        setNarrative(result, "Active patient-directed synthetic exchange consent for "
                + approvedConsent.getPatient().getDisplayName() + ", permitting "
                + approvedConsent.getPurpose().label() + " exchange from "
                + approvedConsent.getRequesterOrganization().getName() + " to "
                + approvedConsent.getRecipientOrganization().getName() + ".");
        return result;
    }

    private Provenance createConsentDecisionProvenance(ConsentEntity approvedConsent) {
        Provenance provenance = new Provenance();
        provenance.setId(consentDecisionProvenanceId(approvedConsent));
        provenance.setRecorded(Date.from(consentVerificationTime(approvedConsent)));
        provenance.setActivity(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/v3-DataOperation",
                "CREATE",
                "create"
        )));
        provenance.addTarget(new Reference("Consent/" + approvedConsent.getId())
                .setDisplay("Patient-directed exchange consent"));
        provenance.addTarget(new Reference("DocumentReference/" + consentSourceId(approvedConsent))
                .setDisplay("Synthetic patient consent decision source"));
        Provenance.ProvenanceAgentComponent patientAgent = provenance.addAgent();
        patientAgent.setType(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/provenance-participant-type",
                "author",
                "Author"
        )));
        patientAgent.setWho(patientReference(approvedConsent));
        provenance.addEntity()
                .setRole(Provenance.ProvenanceEntityRole.SOURCE)
                .setWhat(new Reference("DocumentReference/" + consentSourceId(approvedConsent))
                        .setDisplay("Synthetic patient consent decision source"));
        tagSynthetic(provenance);
        setNarrative(provenance, "Synthetic provenance recording the patient's verified consent decision.");
        return provenance;
    }

    private Provenance createProvenance(
            Bundle bundle,
            OrganizationEntity sender,
            OrganizationEntity recipient,
            String suffix,
            Instant now
    ) {
        Provenance result = new Provenance();
        result.setId("synthetic-provenance-" + suffix);
        result.setRecorded(Date.from(now));
        result.setActivity(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/v3-DataOperation",
                "CREATE",
                "create"
        )));
        for (Bundle.BundleEntryComponent entry : bundle.getEntry()) {
            Resource resource = entry.getResource();
            if (resource != null) {
                result.addTarget(new Reference(resource.fhirType() + "/"
                        + resource.getIdElement().getIdPart()));
            }
        }
        Provenance.ProvenanceAgentComponent agent = result.addAgent();
        agent.setType(new CodeableConcept().addCoding(new Coding(
                "http://terminology.hl7.org/CodeSystem/provenance-participant-type",
                "author",
                "Author"
        )));
        agent.setWho(new Reference(practitionerRoleReference(sender))
                .setDisplay(sender.getName() + " Synthetic Exchange Clinician"));
        agent.setOnBehalfOf(new Reference("Organization/" + sender.getId())
                .setDisplay(sender.getName()));

        Provenance.ProvenanceAgentComponent recipientAgent = result.addAgent();
        recipientAgent.setWho(new Reference(practitionerRoleReference(recipient))
                .setDisplay(recipient.getName() + " Synthetic Exchange Clinician"));
        recipientAgent.setOnBehalfOf(new Reference("Organization/" + recipient.getId())
                .setDisplay(recipient.getName()));
        tagSynthetic(result);
        setNarrative(result, "Synthetic exchange provenance from " + sender.getName()
                + " to " + recipient.getName() + ".");
        return result;
    }

    private Reference patientReference(ConsentEntity consent) {
        return new Reference("Patient/" + consent.getPatient().getFhirPatientId())
                .setDisplay(consent.getPatient().getDisplayName());
    }

    private Reference organizationReference(OrganizationEntity organization) {
        return new Reference("Organization/" + organization.getId())
                .setDisplay(organization.getName());
    }

    private Instant consentVerificationTime(ConsentEntity consent) {
        return consent.getDecisionAt() == null ? consent.getUpdatedAt() : consent.getDecisionAt();
    }

    private String consentSourceId(ConsentEntity consent) {
        return "consent-source-" + stableConsentArtifactSuffix(consent);
    }

    private String consentDecisionProvenanceId(ConsentEntity consent) {
        return "consent-provenance-" + stableConsentArtifactSuffix(consent);
    }

    private String stableConsentArtifactSuffix(ConsentEntity consent) {
        return UUID.nameUUIDFromBytes(consent.getId().getBytes(StandardCharsets.UTF_8)).toString();
    }

    private String consentDecisionRecord(ConsentEntity consent, Instant verificationTime) {
        return String.join("\n",
                "Synthetic Prototype — No Real Patient Data",
                "Patient: " + consent.getPatient().getDisplayName(),
                "Requester: " + consent.getRequesterOrganization().getName(),
                "Recipient: " + consent.getRecipientOrganization().getName(),
                "Purpose: " + consent.getPurpose().name() + " (" + consent.getPurpose().actReasonCode() + ")",
                "Permitted actions: disclose, access",
                "Resource scope: " + String.join(", ",
                        patientAuthorizedResourceTypes(consent).stream().sorted().toList()),
                "Clinical data period: " + consent.getDataPeriodStart() + " to " + consent.getDataPeriodEnd(),
                "Consent effective period: " + consent.getEffectiveAt() + " to " + consent.getExpiresAt(),
                "Decision: APPROVED",
                "Verification time: " + verificationTime
        );
    }

    private Set<String> patientAuthorizedResourceTypes(ConsentEntity consent) {
        Set<String> authorized = new LinkedHashSet<>(
                fhirService.parseResourceTypeScope(consent.getResourceTypes()));
        authorized.removeAll(fhirService.automaticExchangeResourceTypes());
        // AuditEvent is exchange-system evidence maintained in the separate audit timeline.
        authorized.remove("AuditEvent");
        return Set.copyOf(authorized);
    }

    private void requireCurrentlyApproved(ConsentEntity consent) {
        Objects.requireNonNull(consent, "approvedConsent is required");
        Instant now = Instant.now();
        if (consent.getStatus() != ConsentStatus.APPROVED) {
            throw new IllegalStateException("Consent must be approved before FHIR data is generated");
        }
        if (consent.getEffectiveAt().isAfter(now) || !consent.getExpiresAt().isAfter(now)) {
            throw new IllegalStateException("Consent is not currently effective");
        }
    }

    private void addEntry(Bundle bundle, Resource resource) {
        bundle.addEntry()
                .setFullUrl(FHIR_BASE + resource.fhirType() + "/" + resource.getIdElement().getIdPart())
                .setResource(resource);
    }

    private void addEntryIfAbsent(Bundle bundle, Resource resource) {
        boolean alreadyPresent = bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .filter(Objects::nonNull)
                .anyMatch(existing -> existing.fhirType().equals(resource.fhirType())
                        && existing.getIdElement().getIdPart().equals(resource.getIdElement().getIdPart()));
        if (!alreadyPresent) {
            addEntry(bundle, resource);
        }
    }

    private void tagSynthetic(Resource resource) {
        Meta meta = resource.hasMeta() ? resource.getMeta() : new Meta();
        meta.addTag(SYNTHETIC_TAG_SYSTEM, SYNTHETIC_TAG_CODE, "Synthetic demonstration data");
        resource.setMeta(meta);
    }

    private void setNarrative(DomainResource resource, String summary) {
        XhtmlNode div = new XhtmlNode(NodeType.Element, "div")
                .setAttribute("xmlns", "http://www.w3.org/1999/xhtml");
        div.addText(summary);
        resource.setText(new Narrative()
                .setStatus(Narrative.NarrativeStatus.GENERATED)
                .setDiv(div));
    }

    private boolean hasSyntheticTag(Resource resource) {
        return resource.hasMeta() && resource.getMeta().getTag().stream()
                .anyMatch(tag -> SYNTHETIC_TAG_SYSTEM.equals(tag.getSystem())
                        && SYNTHETIC_TAG_CODE.equals(tag.getCode()));
    }

    private boolean isPatientReference(
            Reference reference,
            Set<String> authorizedPatientReferences
    ) {
        String referenceValue = reference.getReference();
        if (referenceValue != null && authorizedPatientReferences.contains(referenceValue)) {
            return true;
        }
        if (isPatientType(reference.getType())) {
            return true;
        }
        if (reference.hasIdentifier()
                && SYNTHETIC_PATIENT_IDENTIFIER_SYSTEM.equals(reference.getIdentifier().getSystem())) {
            return true;
        }
        if (referenceValue == null || referenceValue.isBlank()) {
            return false;
        }
        org.hl7.fhir.r4.model.IdType referenceId = new org.hl7.fhir.r4.model.IdType(referenceValue);
        return "Patient".equals(referenceId.getResourceType());
    }

    private boolean isAuthorizedPatientReference(
            Reference reference,
            PatientEntity authorizedPatient,
            Set<String> authorizedPatientReferences
    ) {
        String referenceValue = reference.getReference();
        if (!reference.hasReference() && reference.hasIdentifier()) {
            return SYNTHETIC_PATIENT_IDENTIFIER_SYSTEM.equals(reference.getIdentifier().getSystem())
                    && authorizedPatient.getId().equals(reference.getIdentifier().getValue());
        }
        if (referenceValue == null || referenceValue.isBlank()) {
            return false;
        }
        if (authorizedPatientReferences.contains(referenceValue)) {
            return true;
        }
        org.hl7.fhir.r4.model.IdType referenceId = new org.hl7.fhir.r4.model.IdType(referenceValue);
        return "Patient".equals(referenceId.getResourceType())
                && authorizedPatient.getFhirPatientId().equals(referenceId.getIdPart());
    }

    private boolean isPatientType(String type) {
        return type != null && ("Patient".equals(type) || type.endsWith("/Patient"));
    }

    private void walk(Base root, java.util.function.Consumer<Base> visitor) {
        Deque<Base> pending = new ArrayDeque<>();
        Set<Base> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        pending.push(root);
        while (!pending.isEmpty()) {
            Base current = pending.pop();
            if (!visited.add(current)) {
                continue;
            }
            visitor.accept(current);
            current.children().stream()
                    .flatMap(property -> property.getValues().stream())
                    .filter(Objects::nonNull)
                    .forEach(pending::push);
        }
    }

    private FhirIssueDto issue(String code, String location, String message) {
        return new FhirIssueDto("error", code, location, message);
    }

    private String practitionerId(OrganizationEntity organization) {
        return "synthetic-practitioner-" + organization.getId();
    }

    private String practitionerRoleId(OrganizationEntity organization) {
        return "synthetic-practitioner-role-" + organization.getId();
    }

    private String practitionerRoleReference(OrganizationEntity organization) {
        return "PractitionerRole/" + practitionerRoleId(organization);
    }
}
