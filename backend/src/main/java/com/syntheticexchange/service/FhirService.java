package com.syntheticexchange.service;

import ca.uhn.fhir.context.FhirContext;
import ca.uhn.fhir.context.support.DefaultProfileValidationSupport;
import ca.uhn.fhir.parser.DataFormatException;
import ca.uhn.fhir.parser.IParser;
import ca.uhn.fhir.parser.StrictErrorHandler;
import ca.uhn.fhir.validation.FhirValidator;
import ca.uhn.fhir.validation.SingleValidationMessage;
import ca.uhn.fhir.validation.ValidationResult;
import com.syntheticexchange.dto.FhirResourceTypeCatalogItem;
import com.syntheticexchange.dto.fhir.FhirIssueDto;
import com.syntheticexchange.dto.fhir.FhirValidationResultDto;
import org.hl7.fhir.common.hapi.validation.support.CommonCodeSystemsTerminologyService;
import org.hl7.fhir.common.hapi.validation.support.InMemoryTerminologyServerValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.PrePopulatedValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.SnapshotGeneratingValidationSupport;
import org.hl7.fhir.common.hapi.validation.support.ValidationSupportChain;
import org.hl7.fhir.common.hapi.validation.validator.FhirInstanceValidator;
import org.hl7.fhir.instance.model.api.IBaseResource;
import org.hl7.fhir.r4.model.Bundle;
import org.hl7.fhir.r4.model.CodeSystem;
import org.hl7.fhir.r4.model.Enumerations;
import org.hl7.fhir.r4.model.Resource;
import org.hl7.fhir.r4.model.ValueSet;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Service
public class FhirService {
    private static final int MAX_BUNDLE_JSON_CHARS = 5 * 1024 * 1024;
    private static final int MAX_ISSUE_MESSAGE_CHARS = 500;
    private static final String PROJECT_CONSENT_POLICY_SYSTEM =
            "https://synthetic.example/fhir/CodeSystem/consent-policy";
    private static final String CONSENT_POLICY_VALUE_SET =
            "http://hl7.org/fhir/ValueSet/consent-policy";

    private static final Set<String> SUPPORTED_RESOURCE_TYPES = Set.of(
            "Patient",
            "Encounter",
            "Observation",
            "Consent",
            "AuditEvent",
            "Provenance",
            "Organization",
            "Practitioner",
            "PractitionerRole",
            "Condition",
            "Procedure",
            "MedicationRequest",
            "MedicationStatement",
            "DiagnosticReport",
            "AllergyIntolerance",
            "Immunization",
            "CarePlan",
            "Goal",
            "DocumentReference"
    );

    private static final Set<String> SYNTHETIC_SELECTABLE_RESOURCE_TYPES = Set.of(
            "Patient", "Encounter", "Observation", "Condition"
    );

    private static final Set<String> AUTOMATIC_EXCHANGE_RESOURCE_TYPES = Set.of(
            "Consent", "DocumentReference", "Organization", "Provenance",
            "Practitioner", "PractitionerRole"
    );

    private static final Set<String> SYNTHETIC_GENERATED_RESOURCE_TYPES = Set.of(
            "Patient", "Encounter", "Observation", "Condition",
            "Consent", "DocumentReference", "Organization", "Provenance",
            "Practitioner", "PractitionerRole", "AuditEvent"
    );

    private static final Map<String, String> RESOURCE_DESCRIPTIONS = Map.ofEntries(
            Map.entry("Patient", "Synthetic patient demographics and identifiers."),
            Map.entry("Encounter", "A synthetic ambulatory care encounter."),
            Map.entry("Observation", "A synthetic clinical measurement linked to the patient."),
            Map.entry("Condition", "A synthetic problem or diagnosis recorded for the patient."),
            Map.entry("Consent", "System-generated evidence of the patient's exchange decision."),
            Map.entry("Provenance", "System-generated lineage for resources in the exchange package."),
            Map.entry("Practitioner", "System-generated synthetic provider identity."),
            Map.entry("PractitionerRole", "System-generated provider role and organization relationship."),
            Map.entry("AuditEvent", "Generated in the audit timeline rather than selected as patient data."),
            Map.entry("Organization", "System-generated synthetic exchange organization and consent custodian."),
            Map.entry("Procedure", "Procedure generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("MedicationRequest", "Medication request generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("MedicationStatement", "Medication statement generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("DiagnosticReport", "Diagnostic report generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("AllergyIntolerance", "Allergy and intolerance generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("Immunization", "Immunization generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("CarePlan", "Care plan generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("Goal", "Goal generation is planned; uploaded R4 resources can still be validated."),
            Map.entry("DocumentReference", "System-generated synthetic source record for the patient's consent decision.")
    );

    private final FhirContext fhirContext;
    private final FhirValidator validator;

    public FhirService() {
        this.fhirContext = FhirContext.forR4Cached();

        DefaultProfileValidationSupport defaultSupport =
                new DefaultProfileValidationSupport(fhirContext);
        PrePopulatedValidationSupport projectTerminology =
                projectTerminology(defaultSupport);

        ValidationSupportChain validationSupport = new ValidationSupportChain(
                projectTerminology,
                defaultSupport,
                new CommonCodeSystemsTerminologyService(fhirContext),
                new InMemoryTerminologyServerValidationSupport(fhirContext),
                new SnapshotGeneratingValidationSupport(fhirContext)
        );
        FhirInstanceValidator instanceValidator = new FhirInstanceValidator(validationSupport);
        instanceValidator.setAnyExtensionsAllowed(false);
        instanceValidator.setErrorForUnknownProfiles(true);

        this.validator = fhirContext.newValidator();
        this.validator.registerValidatorModule(instanceValidator);
    }

    private PrePopulatedValidationSupport projectTerminology(
            DefaultProfileValidationSupport defaultSupport
    ) {
        PrePopulatedValidationSupport support = new PrePopulatedValidationSupport(fhirContext);

        CodeSystem consentPolicy = new CodeSystem();
        consentPolicy.setId("synthetic-consent-policy");
        consentPolicy.setUrl(PROJECT_CONSENT_POLICY_SYSTEM);
        consentPolicy.setStatus(Enumerations.PublicationStatus.ACTIVE);
        consentPolicy.setContent(CodeSystem.CodeSystemContentMode.COMPLETE);
        consentPolicy.addConcept()
                .setCode("patient-directed-exchange")
                .setDisplay("Patient-Directed Electronic Information Exchange Consent")
                .setDefinition("Project-specific policy for a verified patient-directed synthetic exchange.");
        support.addCodeSystem(consentPolicy);

        CodeSystem loincFragment = new CodeSystem();
        loincFragment.setId("synthetic-loinc-fragment");
        loincFragment.setUrl("http://loinc.org");
        loincFragment.setStatus(Enumerations.PublicationStatus.ACTIVE);
        loincFragment.setContent(CodeSystem.CodeSystemContentMode.FRAGMENT);
        loincFragment.addConcept()
                .setCode("59284-0")
                .setDisplay("Patient Consent");
        support.addCodeSystem(loincFragment);

        ValueSet augmentedConsentPolicies = defaultSupport.fetchValueSet(CONSENT_POLICY_VALUE_SET)
                instanceof ValueSet existing
                ? existing.copy()
                : new ValueSet()
                        .setUrl(CONSENT_POLICY_VALUE_SET)
                        .setStatus(Enumerations.PublicationStatus.ACTIVE);
        augmentedConsentPolicies.getCompose().addInclude()
                .setSystem(PROJECT_CONSENT_POLICY_SYSTEM);
        support.addValueSet(augmentedConsentPolicies);
        return support;
    }

    public Bundle parseBundleStrict(String bundleJson) {
        requireAcceptableInput(bundleJson);
        try {
            IBaseResource parsed = strictJsonParser().parseResource(bundleJson);
            if (!(parsed instanceof Bundle bundle)) {
                throw new FhirValidationException(
                        "FHIR payload must be an R4 Bundle",
                        List.of(issue("error", "bundle-required", "resourceType",
                                "The top-level FHIR resource must be a Bundle."))
                );
            }
            return bundle;
        } catch (FhirValidationException exception) {
            throw exception;
        } catch (DataFormatException | IllegalArgumentException exception) {
            throw new FhirValidationException(
                    "FHIR JSON could not be parsed",
                    List.of(issue("error", "invalid-json", null, safeMessage(exception)))
            );
        }
    }

    public FhirValidationResultDto validateBundleJson(String bundleJson) {
        return validateBundleJson(bundleJson, null);
    }

    public FhirValidationResultDto validateBundleJson(
            String bundleJson,
            Collection<String> approvedResourceTypes
    ) {
        try {
            return validateBundle(parseBundleStrict(bundleJson), approvedResourceTypes);
        } catch (FhirValidationException exception) {
            return new FhirValidationResultDto(false, exception.getIssues(), Set.of());
        }
    }

    public FhirValidationResultDto validateBundle(Bundle bundle) {
        return validateBundle(bundle, null);
    }

    public FhirValidationResultDto validateBundle(
            Bundle bundle,
            Collection<String> approvedResourceTypes
    ) {
        Objects.requireNonNull(bundle, "bundle is required");
        List<FhirIssueDto> issues = new ArrayList<>();
        Set<String> resourceTypes = collectResourceTypes(bundle);

        if (bundle.getType() == null) {
            issues.add(issue("error", "bundle-type-required", "Bundle.type",
                    "Bundle.type is required."));
        }

        for (int index = 0; index < bundle.getEntry().size(); index++) {
            Resource resource = bundle.getEntry().get(index).getResource();
            if (resource == null) {
                issues.add(issue("error", "resource-required", "Bundle.entry[" + index + "].resource",
                        "Every Bundle entry must contain a resource."));
                continue;
            }
            String resourceType = resource.fhirType();
            if (!SUPPORTED_RESOURCE_TYPES.contains(resourceType)) {
                issues.add(issue("error", "unsupported-resource-type",
                        "Bundle.entry[" + index + "].resource",
                        resourceType + " is not supported by this exchange."));
            }
        }

        if (approvedResourceTypes != null) {
            Set<String> approved = normalizeResourceTypes(approvedResourceTypes);
            for (String resourceType : resourceTypes) {
                if (!approved.contains(resourceType)) {
                    issues.add(issue("error", "outside-approved-scope", "Bundle.entry.resource",
                            resourceType + " is outside the approved consent scope."));
                }
            }
        }

        ValidationResult validationResult = validator.validateWithResult(bundle);
        validationResult.getMessages().stream()
                .map(this::toIssue)
                .forEach(issues::add);

        boolean hasError = issues.stream().anyMatch(this::isError);
        return new FhirValidationResultDto(!hasError, issues, resourceTypes);
    }

    public Bundle requireValidBundle(String bundleJson, Collection<String> approvedResourceTypes) {
        Bundle bundle = parseBundleStrict(bundleJson);
        FhirValidationResultDto validation = validateBundle(bundle, approvedResourceTypes);
        if (!validation.valid()) {
            throw new FhirValidationException("FHIR Bundle failed validation", validation.issues());
        }
        return bundle;
    }

    public Set<String> collectResourceTypes(Bundle bundle) {
        Objects.requireNonNull(bundle, "bundle is required");
        Set<String> resourceTypes = new LinkedHashSet<>();
        bundle.getEntry().stream()
                .map(Bundle.BundleEntryComponent::getResource)
                .filter(Objects::nonNull)
                .map(Resource::fhirType)
                .forEach(resourceTypes::add);
        return Set.copyOf(resourceTypes);
    }

    public Set<String> parseResourceTypeScope(String commaDelimitedResourceTypes) {
        if (commaDelimitedResourceTypes == null || commaDelimitedResourceTypes.isBlank()) {
            return Set.of();
        }
        return normalizeResourceTypes(List.of(commaDelimitedResourceTypes.split(",")));
    }

    public Set<String> normalizeResourceTypes(Collection<String> resourceTypes) {
        Objects.requireNonNull(resourceTypes, "resourceTypes is required");
        Set<String> normalized = new LinkedHashSet<>();
        for (String requested : resourceTypes) {
            if (requested == null || requested.isBlank()) {
                continue;
            }
            String trimmed = requested.trim();
            SUPPORTED_RESOURCE_TYPES.stream()
                    .filter(supported -> supported.equalsIgnoreCase(trimmed))
                    .findFirst()
                    .ifPresentOrElse(
                            normalized::add,
                            () -> normalized.add(trimmed)
                    );
        }
        return Set.copyOf(normalized);
    }

    public String encodeBundle(Bundle bundle) {
        Objects.requireNonNull(bundle, "bundle is required");
        return jsonParser().encodeResourceToString(bundle);
    }

    public String encodeResource(IBaseResource resource) {
        Objects.requireNonNull(resource, "resource is required");
        return jsonParser().encodeResourceToString(resource);
    }

    public Set<String> supportedResourceTypes() {
        return SUPPORTED_RESOURCE_TYPES;
    }

    public Set<String> syntheticSelectableResourceTypes() {
        return SYNTHETIC_SELECTABLE_RESOURCE_TYPES;
    }

    public Set<String> automaticExchangeResourceTypes() {
        return AUTOMATIC_EXCHANGE_RESOURCE_TYPES;
    }

    public Set<String> syntheticGeneratedResourceTypes() {
        return SYNTHETIC_GENERATED_RESOURCE_TYPES;
    }

    public Set<String> additionalValidatedResourceTypes() {
        Set<String> additional = new LinkedHashSet<>(SUPPORTED_RESOURCE_TYPES);
        additional.removeAll(SYNTHETIC_GENERATED_RESOURCE_TYPES);
        return Set.copyOf(additional);
    }

    public List<FhirResourceTypeCatalogItem> resourceTypeCatalog() {
        List<FhirResourceTypeCatalogItem> catalog = new ArrayList<>();
        SYNTHETIC_SELECTABLE_RESOURCE_TYPES.stream().sorted()
                .map(type -> catalogItem(type, true, "AVAILABLE"))
                .forEach(catalog::add);
        AUTOMATIC_EXCHANGE_RESOURCE_TYPES.stream().sorted()
                .map(type -> catalogItem(type, false, "SYSTEM_GENERATED"))
                .forEach(catalog::add);
        SUPPORTED_RESOURCE_TYPES.stream()
                .filter(type -> !SYNTHETIC_SELECTABLE_RESOURCE_TYPES.contains(type))
                .filter(type -> !AUTOMATIC_EXCHANGE_RESOURCE_TYPES.contains(type))
                .sorted()
                .map(type -> catalogItem(type, false,
                        "AuditEvent".equals(type) ? "SYSTEM_GENERATED" : "PLANNED"))
                .forEach(catalog::add);
        catalog.add(new FhirResourceTypeCatalogItem(
                "Bundle",
                "FHIR Bundle",
                "The exchange container; it is not a selectable patient-data category.",
                false,
                "CONTAINER"
        ));
        return List.copyOf(catalog);
    }

    private IParser strictJsonParser() {
        return jsonParser().setParserErrorHandler(new StrictErrorHandler());
    }

    private FhirResourceTypeCatalogItem catalogItem(String type, boolean selectable, String status) {
        return new FhirResourceTypeCatalogItem(
                type,
                splitCamelCase(type),
                RESOURCE_DESCRIPTIONS.getOrDefault(type, type + " synthetic generation is planned."),
                selectable,
                status
        );
    }

    private String splitCamelCase(String value) {
        return value.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
    }

    private IParser jsonParser() {
        return fhirContext.newJsonParser().setPrettyPrint(false);
    }

    private void requireAcceptableInput(String bundleJson) {
        if (bundleJson == null || bundleJson.isBlank()) {
            throw new FhirValidationException(
                    "FHIR JSON is required",
                    List.of(issue("error", "required", null, "FHIR Bundle JSON is required."))
            );
        }
        if (bundleJson.length() > MAX_BUNDLE_JSON_CHARS) {
            throw new FhirValidationException(
                    "FHIR JSON exceeds the size limit",
                    List.of(issue("error", "too-large", null,
                            "FHIR Bundle JSON must not exceed 5 MiB."))
            );
        }
    }

    private FhirIssueDto toIssue(SingleValidationMessage message) {
        String severity = message.getSeverity() == null
                ? "error"
                : message.getSeverity().getCode().toLowerCase(Locale.ROOT);
        return issue(
                severity,
                blankToDefault(message.getMessageId(), "fhir-validation"),
                message.getLocationString(),
                truncate(blankToDefault(message.getMessage(), "FHIR validation failed."))
        );
    }

    private boolean isError(FhirIssueDto issue) {
        return "error".equalsIgnoreCase(issue.severity())
                || "fatal".equalsIgnoreCase(issue.severity());
    }

    private FhirIssueDto issue(String severity, String code, String location, String message) {
        return new FhirIssueDto(severity, code, location, truncate(message));
    }

    private String safeMessage(Exception exception) {
        return truncate(blankToDefault(exception.getMessage(), "FHIR JSON is malformed."));
    }

    private String truncate(String value) {
        if (value == null || value.length() <= MAX_ISSUE_MESSAGE_CHARS) {
            return value;
        }
        return value.substring(0, MAX_ISSUE_MESSAGE_CHARS) + "…";
    }

    private String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
