package com.syntheticexchange.workflow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.syntheticexchange.domain.PurposeOfUse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ExchangeWorkflowIntegrationTest {
    private static final String DEMO_PASSWORD = "demo-password";
    private static final String FACILITY_A_EMAIL = "facility.a@synthetic.example";
    private static final String PATIENT_EMAIL = "patient@synthetic.example";
    private static final String FACILITY_B_EMAIL = "facility.b@synthetic.example";

    private static final String PATIENT_ID = "patient-synthetic-001";
    private static final String FHIR_PATIENT_ID = "synthetic-patient-001";
    private static final String RECIPIENT_ORGANIZATION_ID = "org-b";
    private static final String CORRELATION_HEADER = "X-Correlation-ID";
    private static final String SYNTHETIC_TAG_SYSTEM = "https://synthetic.example/fhir/tags";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String facilityAToken;
    private String patientToken;
    private String facilityBToken;

    @BeforeAll
    void authenticateSyntheticDemoIdentities() throws Exception {
        facilityAToken = login(FACILITY_A_EMAIL);
        patientToken = login(PATIENT_EMAIL);
        facilityBToken = login(FACILITY_B_EMAIL);
    }

    @Test
    void completesFacilityAToPatientToFacilityBWorkflowAndPublishesFhirAuditTimeline() throws Exception {
        mockMvc.perform(get("/api/organizations")
                        .header(HttpHeaders.AUTHORIZATION, bearer(facilityAToken)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[?(@.id == 'org-a')]").exists())
                .andExpect(jsonPath("$[?(@.id == 'org-b')]").exists());

        mockMvc.perform(get("/api/patients")
                        .header(HttpHeaders.AUTHORIZATION, bearer(facilityAToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(PATIENT_ID))
                .andExpect(jsonPath("$[0].synthetic").value(true));

        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(7, ChronoUnit.DAYS)
        );
        assertThat(created.response().path("status").asText()).isEqualTo("CONSENT_PENDING");
        assertThat(created.response().path("senderOrganizationId").asText()).isEqualTo("org-a");
        assertThat(created.response().path("recipientOrganizationId").asText()).isEqualTo("org-b");

        JsonNode patientConsents = getJson("/api/consents", patientToken);
        JsonNode pendingConsent = findById(patientConsents, created.consentId());
        assertThat(pendingConsent.path("patientId").asText()).isEqualTo(PATIENT_ID);
        assertThat(pendingConsent.path("status").asText()).isEqualTo("PENDING");
        assertThat(pendingConsent.path("purposeOfUse").asText()).isEqualTo("TREATMENT");
        assertThat(pendingConsent.path("requestedActions")).anySatisfy(action ->
                assertThat(action.asText()).isEqualTo("DISCLOSE"));
        assertThat(pendingConsent.path("requestedActions")).anySatisfy(action ->
                assertThat(action.asText()).isEqualTo("ACCESS"));
        assertThat(pendingConsent.path("dataPeriodStart").isTextual()).isTrue();
        assertThat(pendingConsent.path("dataPeriodEnd").isTextual()).isTrue();

        JsonNode approvedConsent = decideConsent(created.consentId(), "APPROVE");
        assertThat(approvedConsent.path("status").asText()).isEqualTo("APPROVED");
        assertThat(approvedConsent.path("decisionAt").isTextual()).isTrue();

        JsonNode delivery = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", true),
                200
        );
        assertThat(delivery.path("transfer").path("status").asText()).isEqualTo("DELIVERED");
        assertThat(delivery.path("validation").path("valid").asBoolean()).isTrue();
        assertThat(delivery.path("transfer").path("bundleHash").asText()).isNotBlank();
        assertBundleContainsRequiredExchangeResources(delivery.path("bundle"));

        JsonNode access = postWithoutBody(
                "/api/transfers/" + created.transferId() + "/access",
                facilityBToken,
                200
        );
        assertThat(access.path("transfer").path("status").asText()).isEqualTo("ACCESSED");
        assertThat(access.path("transfer").path("accessedAt").isTextual()).isTrue();
        assertThat(access.path("consentState").asText()).isEqualTo("APPROVED");
        assertThat(access.path("packageIntegrity").asText()).isEqualTo("VERIFIED");
        assertThat(access.path("fhirValidationState").asText()).isEqualTo("VALID");
        assertThat(access.path("accessStatus").asText()).isEqualTo("ACCESSED");
        assertBundleContainsRequiredExchangeResources(access.path("bundle"));

        JsonNode facilityBTransfers = getJson("/api/transfers", facilityBToken);
        assertThat(findById(facilityBTransfers, created.transferId()).path("status").asText())
                .isEqualTo("ACCESSED");

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityBToken
        );
        assertAuditTimelineContains(timeline,
                "TRANSFER_REQUESTED",
                "CONSENT_APPROVED",
                "FHIR_VALIDATED",
                "ENCRYPTED",
                "UPLOADED",
                "DELIVERED",
                "DECRYPTED",
                "DOWNLOADED",
                "VIEWED");
        assertThat(timeline).allSatisfy(event -> {
            assertThat(event.path("correlationId").asText()).isEqualTo(created.correlationId());
            assertThat(event.path("purpose").asText()).isEqualTo("TREATMENT");
            assertThat(event.path("purposeCode").asText()).isEqualTo("TREAT");
            assertThat(event.path("purposeLabel").asText()).isEqualTo("Treatment");
            assertThat(event.path("consentReference").asText())
                    .isEqualTo("Consent/" + created.consentId());
            JsonNode fhirAuditEvent = readJson(event.path("fhirAuditEventJson").asText());
            assertThat(fhirAuditEvent.path("resourceType").asText()).isEqualTo("AuditEvent");
            assertThat(fhirAuditEvent.path("agent").get(0).path("purposeOfUse").get(0)
                    .path("coding").get(0).path("code").asText()).isEqualTo("TREAT");
            assertThat(fhirAuditEvent.path("entity").get(0).path("what").path("identifier")
                    .path("system").asText())
                    .isEqualTo("https://synthetic.example/identifiers/transfer");
            assertThat(fhirAuditEvent.path("entity").get(0).path("what").path("reference")
                    .isMissingNode()).isTrue();
            assertThat(fhirAuditEvent.path("entity").get(1).path("what")
                    .path("reference").isMissingNode()).isTrue();
            assertThat(fhirAuditEvent.path("entity").get(1).path("what").path("identifier")
                    .path("system").asText())
                    .isEqualTo("https://synthetic.example/identifiers/consent");
            assertThat(fhirAuditEvent.path("entity").get(1).path("what").path("identifier")
                    .path("value").asText()).isEqualTo(created.consentId());
        });

        JsonNode chain = getJson("/api/audits/chain", facilityBToken);
        assertThat(chain.path("valid").asBoolean()).isTrue();
        assertThat(chain.path("chainValid").asBoolean()).isTrue();
        assertThat(chain.path("recordsChecked").asLong()).isGreaterThan(0);
        assertThat(chain.path("events")).anySatisfy(event ->
                assertThat(event.path("correlationId").asText()).isEqualTo(created.correlationId()));

        JsonNode readiness = getJson("/api/dashboard/readiness", facilityAToken);
        assertReadinessRate(readiness, "completeness");
        assertReadinessRate(readiness, "codingCoverage");
        assertReadinessRate(readiness, "provenanceCompleteness");
        assertReadinessRate(readiness, "consentEligibility");
        assertReadinessRate(readiness, "validationRate");
        assertReadinessRate(readiness, "validFhirBundleRate");
        assertReadinessRate(readiness, "activeConsentCoverage");
        assertReadinessRate(readiness, "auditEventCompleteness");
        assertReadinessRate(readiness, "integrityVerificationRate");
        assertThat(readiness.path("validationRate").asDouble())
                .isEqualTo(readiness.path("validFhirBundleRate").asDouble());
        assertThat(readiness.path("consentEligibility").asDouble())
                .isEqualTo(readiness.path("activeConsentCoverage").asDouble());
        assertThat(readiness.path("validFhirBundleRate").asDouble()).isGreaterThan(0.0);
        assertThat(readiness.path("provenanceCompleteness").asDouble()).isGreaterThan(0.0);
        assertThat(readiness.path("auditEventCompleteness").asDouble()).isGreaterThan(0.0);
        assertThat(readiness.path("integrityVerificationRate").asDouble()).isGreaterThan(0.0);
        assertThat(readiness.path("blockedRequestCount").isIntegralNumber()).isTrue();
        assertThat(readiness.path("blockedRequestCount").asLong()).isGreaterThanOrEqualTo(0L);
        assertThat(readiness.path("blockedRequestCount").asLong())
                .isLessThanOrEqualTo(readiness.path("visibleTransferCount").asLong());
        assertThat(readiness.path("supportedResourceTypeCount").asInt()).isEqualTo(19);
        assertThat(readiness.path("visibleTransferCount").asLong()).isGreaterThan(0L);
        assertThat(readiness.path("completeTransferCount").asLong())
                .isLessThanOrEqualTo(readiness.path("visibleTransferCount").asLong());
        assertThat(readiness.path("codedTransferCount").asLong())
                .isLessThanOrEqualTo(readiness.path("visibleTransferCount").asLong());
        assertThat(readiness.path("validationEvidenceCount").asLong()).isGreaterThan(0L);
        assertThat(readiness.path("validBundleEvidenceCount").asLong()).isGreaterThan(0L);
        assertThat(readiness.path("integrityVerificationAttemptCount").asLong()).isGreaterThan(0L);
        assertThat(readiness.path("activeConsentCount").asLong())
                .isLessThanOrEqualTo(readiness.path("eligibleConsentRequestCount").asLong());
        assertThat(readiness.path("eligibleConsentRequestCount").asLong())
                .isEqualTo(readiness.path("visibleTransferCount").asLong());
        assertThat(readiness.path("successfulValidationCount").asLong())
                .isEqualTo(readiness.path("validBundleEvidenceCount").asLong());
        assertThat(readiness.path("completedValidationCount").asLong())
                .isEqualTo(readiness.path("validationEvidenceCount").asLong());
        assertThat(readiness.path("completeProvenanceCount").asLong())
                .isLessThanOrEqualTo(readiness.path("eligibleProvenanceCount").asLong());
        assertThat(readiness.path("eligibleProvenanceCount").asLong())
                .isEqualTo(readiness.path("successfulValidationCount").asLong());
        assertThat(readiness.path("completeAuditTrailCount").asLong())
                .isLessThanOrEqualTo(readiness.path("eligibleExchangeCount").asLong());
        assertThat(readiness.path("eligibleExchangeCount").asLong())
                .isEqualTo(readiness.path("visibleTransferCount").asLong());
        assertThat(readiness.path("verifiedPackageCount").asLong())
                .isLessThanOrEqualTo(readiness.path("integrityVerificationAttemptCount").asLong());
        assertThat(readiness.path("syntheticGeneratedResourceTypeCount").asInt()).isEqualTo(11);
        assertThat(readiness.path("additionalValidatedResourceTypeCount").asInt()).isEqualTo(8);
        assertThat(readiness.path("validatorHandledResourceTypeCount").asInt()).isEqualTo(19);
        assertThat(readiness.path("syntheticGeneratedResourceTypeCount").asInt()
                + readiness.path("additionalValidatedResourceTypeCount").asInt())
                .isEqualTo(readiness.path("validatorHandledResourceTypeCount").asInt());
        assertReadinessFormula(readiness, "activeConsentCoverage",
                "activeConsentCount", "eligibleConsentRequestCount");
        assertReadinessFormula(readiness, "consentEligibility",
                "activeConsentCount", "eligibleConsentRequestCount");
        assertReadinessFormula(readiness, "completeness",
                "completeTransferCount", "visibleTransferCount");
        assertReadinessFormula(readiness, "codingCoverage",
                "codedTransferCount", "visibleTransferCount");
        assertReadinessFormula(readiness, "validFhirBundleRate",
                "successfulValidationCount", "completedValidationCount");
        assertReadinessFormula(readiness, "validationRate",
                "successfulValidationCount", "completedValidationCount");
        assertReadinessFormula(readiness, "provenanceCompleteness",
                "completeProvenanceCount", "eligibleProvenanceCount");
        assertReadinessFormula(readiness, "auditEventCompleteness",
                "completeAuditTrailCount", "eligibleExchangeCount");
        assertReadinessFormula(readiness, "integrityVerificationRate",
                "verifiedPackageCount", "integrityVerificationAttemptCount");
    }

    @Test
    void deniedConsentBlocksValidationDeliveryAndRecipientAccess() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );

        JsonNode deniedConsent = decideConsent(created.consentId(), "DENY");
        assertThat(deniedConsent.path("status").asText()).isEqualTo("DENIED");

        JsonNode validationError = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", true),
                403
        );
        assertThat(validationError.path("code").asText()).isEqualTo("CONSENT_DENIED");

        JsonNode accessError = postWithoutBody(
                "/api/transfers/" + created.transferId() + "/access",
                facilityBToken,
                403
        );
        assertThat(accessError.path("code").asText()).isEqualTo("CONSENT_DENIED");

        JsonNode stored = findById(getJson("/api/transfers", facilityAToken), created.transferId());
        assertThat(stored.path("status").asText()).isEqualTo("DENIED");
        assertThat(stored.path("bundleHash").asText()).isBlank();

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityAToken
        );
        assertAuditTimelineContains(timeline, "CONSENT_DENIED", "AUTHORIZATION_DENIED");
        assertThat(eventTypes(timeline)).doesNotContain("DELIVERED", "VIEWED");
    }

    @Test
    void expiredConsentIsPersistedAsExpiredAndBlocksDelivery() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(2, ChronoUnit.HOURS),
                Instant.now().minus(1, ChronoUnit.HOURS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode error = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", true),
                403
        );
        assertThat(error.path("code").asText()).isEqualTo("CONSENT_EXPIRED");

        JsonNode storedTransfer = findById(getJson("/api/transfers", facilityAToken), created.transferId());
        JsonNode storedConsent = findById(getJson("/api/consents", patientToken), created.consentId());
        assertThat(storedTransfer.path("status").asText()).isEqualTo("EXPIRED");
        assertThat(storedConsent.path("status").asText()).isEqualTo("EXPIRED");
        assertThat(storedTransfer.path("bundleHash").asText()).isBlank();

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityAToken
        );
        assertAuditTimelineContains(timeline, "AUTHORIZATION_DENIED");
        assertThat(eventTypes(timeline)).doesNotContain("FHIR_VALIDATED", "DELIVERED", "VIEWED");
    }

    @Test
    void revokedConsentBlocksAccessEvenAfterPackageWasDelivered() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");
        JsonNode delivered = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", true),
                200
        );
        assertThat(delivered.path("transfer").path("status").asText()).isEqualTo("DELIVERED");

        JsonNode revokedConsent = postWithoutBody(
                "/api/consents/" + created.consentId() + "/revoke",
                patientToken,
                200
        );
        assertThat(revokedConsent.path("status").asText()).isEqualTo("REVOKED");

        JsonNode error = postWithoutBody(
                "/api/transfers/" + created.transferId() + "/access",
                facilityBToken,
                403
        );
        assertThat(error.path("code").asText()).isEqualTo("CONSENT_REVOKED");

        JsonNode stored = findById(getJson("/api/transfers", facilityBToken), created.transferId());
        assertThat(stored.path("status").asText()).isEqualTo("REVOKED");

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityBToken
        );
        assertAuditTimelineContains(timeline, "DELIVERED", "CONSENT_REVOKED", "AUTHORIZATION_DENIED");
        assertThat(eventTypes(timeline)).doesNotContain("DECRYPTED", "VIEWED");
    }

    @Test
    void authenticatedOrganizationIdentityCannotBeOverriddenForDeliveryOrAccess() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");
        long blockedRequestsBefore = getJson("/api/dashboard/readiness", facilityAToken)
                .path("blockedRequestCount").asLong();

        JsonNode wrongSender = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityBToken,
                Map.of("useSynthetic", true),
                403
        );
        assertThat(wrongSender.path("code").asText()).isEqualTo("DELIVERY_ORGANIZATION_MISMATCH");

        postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", true),
                200
        );

        JsonNode wrongRecipient = postWithoutBody(
                "/api/transfers/" + created.transferId() + "/access",
                facilityAToken,
                403
        );
        assertThat(wrongRecipient.path("code").asText()).isEqualTo("ACCESS_ORGANIZATION_MISMATCH");

        JsonNode authorizedRecipient = postWithoutBody(
                "/api/transfers/" + created.transferId() + "/access",
                facilityBToken,
                200
        );
        assertThat(authorizedRecipient.path("transfer").path("status").asText()).isEqualTo("ACCESSED");

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityBToken
        );
        long deniedEvents = eventTypes(timeline).stream()
                .filter("AUTHORIZATION_DENIED"::equals)
                .count();
        assertThat(deniedEvents).isGreaterThanOrEqualTo(2);
        JsonNode readinessAfter = getJson("/api/dashboard/readiness", facilityAToken);
        assertThat(readinessAfter.path("blockedRequestCount").asLong())
                .isEqualTo(blockedRequestsBefore + 1L);
    }

    @Test
    void invalidFhirPayloadBlocksDeliveryAndIsAudited() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode error = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("bundle", Map.of("resourceType", "Patient", "id", "not-a-bundle")),
                422
        );
        assertThat(error.path("code").asText()).isEqualTo("FHIR_VALIDATION_FAILED");
        assertThat(error.path("details").path("issues").isArray()).isTrue();

        JsonNode stored = findById(getJson("/api/transfers", facilityAToken), created.transferId());
        assertThat(stored.path("status").asText()).isEqualTo("APPROVED");
        assertThat(stored.path("bundleHash").asText()).isBlank();

        JsonNode timeline = getJson(
                "/api/transfers/" + created.transferId() + "/audits",
                facilityAToken
        );
        assertAuditTimelineContains(timeline, "FHIR_VALIDATION_FAILED");
        assertThat(eventTypes(timeline)).doesNotContain("ENCRYPTED", "UPLOADED", "DELIVERED");
    }

    @Test
    void untaggedUploadedBundleIsRejectedAtTheSyntheticDataBoundary() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode error = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", false, "bundle", manualBundle(
                        FHIR_PATIENT_ID, FHIR_PATIENT_ID, false)),
                422
        );

        assertThat(error.path("code").asText()).isEqualTo("FHIR_VALIDATION_FAILED");
        assertThat(error.path("details").path("issues")).anySatisfy(issue ->
                assertThat(issue.path("code").asText()).isEqualTo("synthetic-tag-required"));
        JsonNode stored = findById(getJson("/api/transfers", facilityAToken), created.transferId());
        assertThat(stored.path("status").asText()).isEqualTo("APPROVED");
        assertThat(stored.path("bundleHash").asText()).isBlank();
    }

    @Test
    void taggedUploadedBundleForAnotherPatientIsRejected() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode error = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", false, "bundle", manualBundle(
                        "different-synthetic-patient", "different-synthetic-patient", true)),
                422
        );

        assertThat(error.path("details").path("issues")).anySatisfy(issue ->
                assertThat(issue.path("code").asText()).isEqualTo("patient-scope-mismatch"));
    }

    @Test
    void patientReferencesInUploadedBundleMustMatchTheAuthorizedPatient() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode error = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", false, "bundle", manualBundle(
                        FHIR_PATIENT_ID, "different-synthetic-patient", true)),
                422
        );

        assertThat(error.path("details").path("issues")).anySatisfy(issue ->
                assertThat(issue.path("code").asText()).isEqualTo("patient-reference-mismatch"));
    }

    @Test
    void taggedUploadedBundleForAuthorizedSyntheticPatientCanBeDelivered() throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS)
        );
        decideConsent(created.consentId(), "APPROVE");

        JsonNode delivery = postJson(
                "/api/transfers/" + created.transferId() + "/validate-and-deliver",
                facilityAToken,
                Map.of("useSynthetic", false, "bundle", manualBundle(
                        FHIR_PATIENT_ID, FHIR_PATIENT_ID, true)),
                200
        );

        assertThat(delivery.path("transfer").path("status").asText()).isEqualTo("DELIVERED");
        assertThat(delivery.path("validation").path("valid").asBoolean()).isTrue();
        assertThat(delivery.path("bundle").path("entry")).anySatisfy(entry -> {
            JsonNode resource = entry.path("resource");
            assertThat(resource.path("resourceType").asText()).isEqualTo("Patient");
            assertThat(resource.path("id").asText()).isEqualTo(FHIR_PATIENT_ID);
        });
    }

    @Test
    void standaloneValidationRequiresSyntheticLabelsWithoutChangingItsResponseShape() throws Exception {
        JsonNode untagged = postJson(
                "/api/fhir/validate",
                facilityAToken,
                manualBundle(FHIR_PATIENT_ID, FHIR_PATIENT_ID, false),
                200
        );
        assertThat(untagged.path("valid").asBoolean()).isFalse();
        assertThat(untagged.path("issues")).anySatisfy(issue ->
                assertThat(issue.path("code").asText()).isEqualTo("synthetic-tag-required"));

        JsonNode tagged = postJson(
                "/api/fhir/validate",
                facilityAToken,
                manualBundle(FHIR_PATIENT_ID, FHIR_PATIENT_ID, true),
                200
        );
        assertThat(tagged.path("valid").asBoolean()).isTrue();
        assertThat(tagged.path("resourceTypes")).anySatisfy(resourceType ->
                assertThat(resourceType.asText()).isEqualTo("Patient"));
    }

    @Test
    void missingAuthenticationCannotReadOrMutateExchangeState() throws Exception {
        mockMvc.perform(get("/api/transfers").header(CORRELATION_HEADER, "workflow-no-auth-read"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(CORRELATION_HEADER, "workflow-no-auth-read"))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(post("/api/transfers/transfer-demo-001/access")
                        .header(CORRELATION_HEADER, "workflow-no-auth-write"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(CORRELATION_HEADER, "workflow-no-auth-write"))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @ParameterizedTest
    @EnumSource(PurposeOfUse.class)
    void acceptsEveryStronglyTypedPurposeWithoutChangingTheJsonContract(PurposeOfUse purpose) throws Exception {
        CreatedTransfer created = createTransfer(
                Instant.now().minus(1, ChronoUnit.MINUTES),
                Instant.now().plus(3, ChronoUnit.DAYS),
                purpose
        );

        assertThat(created.response().path("purpose").asText()).isEqualTo(purpose.name());
        assertThat(created.response().path("purposeOfUse").asText()).isEqualTo(purpose.name());
        JsonNode consent = findById(getJson("/api/consents", patientToken), created.consentId());
        assertThat(consent.path("purpose").asText()).isEqualTo(purpose.name());
        assertThat(consent.path("purposeOfUse").asText()).isEqualTo(purpose.name());
    }

    private CreatedTransfer createTransfer(Instant effectiveAt, Instant expiresAt) throws Exception {
        return createTransfer(effectiveAt, expiresAt, PurposeOfUse.TREATMENT);
    }

    private CreatedTransfer createTransfer(
            Instant effectiveAt,
            Instant expiresAt,
            PurposeOfUse purpose
    ) throws Exception {
        String correlationId = "workflow-" + UUID.randomUUID();
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("patientId", PATIENT_ID);
        request.put("recipientOrganizationId", RECIPIENT_ORGANIZATION_ID);
        request.put("purposeOfUse", purpose.name());
        request.put("requestedResourceTypes", List.of("Patient", "Encounter", "Observation", "Condition"));
        request.put("effectiveAt", effectiveAt.toString());
        request.put("expiresAt", expiresAt.toString());
        request.put("useSynthetic", true);
        // Deliberately spoof browser-supplied identity fields. They are not part of the command
        // model and must never override the organization and user loaded from the JWT subject.
        request.put("senderOrganizationId", "org-b");
        request.put("requestingUserId", "user-facility-b");

        MvcResult result = mockMvc.perform(post("/api/transfers")
                        .header(HttpHeaders.AUTHORIZATION, bearer(facilityAToken))
                        .header(CORRELATION_HEADER, correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(CORRELATION_HEADER, correlationId))
                .andExpect(jsonPath("$.id").isString())
                .andExpect(jsonPath("$.consentId").isString())
                .andReturn();

        JsonNode response = readJson(result.getResponse().getContentAsString());
        return new CreatedTransfer(
                response.path("id").asText(),
                response.path("consentId").asText(),
                correlationId,
                response
        );
    }

    private Map<String, Object> manualBundle(
            String patientResourceId,
            String observationSubjectPatientId,
            boolean syntheticLabels
    ) {
        Map<String, Object> tag = Map.of(
                "system", SYNTHETIC_TAG_SYSTEM,
                "code", "synthetic-data",
                "display", "Synthetic demonstration data"
        );
        Map<String, Object> patient = new LinkedHashMap<>();
        patient.put("resourceType", "Patient");
        patient.put("id", patientResourceId);
        patient.put("active", true);
        patient.put("name", List.of(Map.of("text", "Synthetic Uploaded Patient")));
        if (syntheticLabels) {
            patient.put("meta", Map.of("tag", List.of(tag)));
        }

        Map<String, Object> observation = new LinkedHashMap<>();
        observation.put("resourceType", "Observation");
        observation.put("id", "synthetic-uploaded-observation");
        observation.put("status", "final");
        observation.put("code", Map.of("text", "Synthetic clinical measurement"));
        observation.put("subject", Map.of(
                "reference", "Patient/" + observationSubjectPatientId,
                "display", "Synthetic Uploaded Patient"
        ));
        if (syntheticLabels) {
            observation.put("meta", Map.of("tag", List.of(tag)));
        }

        Map<String, Object> bundle = new LinkedHashMap<>();
        bundle.put("resourceType", "Bundle");
        bundle.put("id", "synthetic-uploaded-bundle-" + UUID.randomUUID());
        bundle.put("type", "collection");
        if (syntheticLabels) {
            bundle.put("meta", Map.of("tag", List.of(tag)));
        }
        bundle.put("entry", List.of(
                Map.of(
                        "fullUrl", "https://synthetic.example/fhir/Patient/" + patientResourceId,
                        "resource", patient
                ),
                Map.of(
                        "fullUrl", "https://synthetic.example/fhir/Observation/synthetic-uploaded-observation",
                        "resource", observation
                )
        ));
        return bundle;
    }

    private JsonNode decideConsent(String consentId, String decision) throws Exception {
        return postJson(
                "/api/consents/" + consentId + "/decision",
                patientToken,
                Map.of("decision", decision),
                200
        );
    }

    private String login(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", DEMO_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn();
        String token = readJson(result.getResponse().getContentAsString()).path("token").asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private JsonNode getJson(String path, String token) throws Exception {
        MvcResult result = mockMvc.perform(get(path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        return readJson(result.getResponse().getContentAsString());
    }

    private JsonNode postJson(
            String path,
            String token,
            Object request,
            int expectedStatus
    ) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        return readJson(result.getResponse().getContentAsString());
    }

    private JsonNode postWithoutBody(String path, String token, int expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().is(expectedStatus))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();
        return readJson(result.getResponse().getContentAsString());
    }

    private JsonNode findById(JsonNode array, String id) {
        assertThat(array.isArray()).isTrue();
        for (JsonNode item : array) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        throw new AssertionError("No response item found for id " + id);
    }

    private void assertBundleContainsRequiredExchangeResources(JsonNode bundle) {
        assertThat(bundle.path("resourceType").asText()).isEqualTo("Bundle");
        assertThat(bundle.path("type").asText()).isNotBlank();
        Set<String> resourceTypes = new LinkedHashSet<>();
        bundle.path("entry").forEach(entry ->
                resourceTypes.add(entry.path("resource").path("resourceType").asText()));
        assertThat(resourceTypes).contains(
                "Patient",
                "Encounter",
                "Observation",
                "Condition",
                "Consent",
                "DocumentReference",
                "Organization",
                "Provenance",
                "Practitioner",
                "PractitionerRole"
        );
    }

    private void assertAuditTimelineContains(JsonNode timeline, String... requiredTypes) {
        assertThat(timeline.isArray()).isTrue();
        assertThat(eventTypes(timeline)).contains(requiredTypes);
    }

    private void assertReadinessRate(JsonNode readiness, String field) {
        assertThat(readiness.path(field).isNumber()).as(field + " is numeric").isTrue();
        assertThat(readiness.path(field).asDouble()).as(field)
                .isBetween(0.0, 1.0);
    }

    private void assertReadinessFormula(
            JsonNode readiness,
            String rateField,
            String numeratorField,
            String denominatorField
    ) {
        long numerator = readiness.path(numeratorField).asLong();
        long denominator = readiness.path(denominatorField).asLong();
        double expected = denominator == 0 ? 0.0 : (double) numerator / denominator;
        assertThat(readiness.path(rateField).asDouble()).isEqualTo(expected);
    }

    private List<String> eventTypes(JsonNode timeline) {
        return timeline.valueStream()
                .map(event -> event.path("eventType").asText())
                .toList();
    }

    private JsonNode readJson(String value) {
        try {
            return objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new AssertionError("Response was not valid JSON", exception);
        }
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record CreatedTransfer(
            String transferId,
            String consentId,
            String correlationId,
            JsonNode response
    ) {
    }
}
