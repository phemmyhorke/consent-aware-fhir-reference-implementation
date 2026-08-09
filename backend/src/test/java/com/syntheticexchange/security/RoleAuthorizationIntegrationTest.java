package com.syntheticexchange.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RoleAuthorizationIntegrationTest {
    private static final String DEMO_PASSWORD = "demo-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String facilityToken;
    private String patientToken;
    private String auditorToken;

    @BeforeAll
    void authenticateEveryRole() throws Exception {
        facilityToken = login("facility.a@synthetic.example");
        patientToken = login("patient@synthetic.example");
        auditorToken = login("auditor@synthetic.example");
    }

    @Test
    void systemAuditorCanReadAllDesignatedOperationalAndAuditViews() throws Exception {
        expectOk(get("/api/organizations"), auditorToken);
        expectOk(get("/api/patients"), auditorToken);
        expectOk(get("/api/transfers"), auditorToken);
        expectOk(get("/api/consents"), auditorToken);
        expectOk(get("/api/transfers/transfer-demo-001/audits"), auditorToken);
        expectOk(get("/api/audits/chain"), auditorToken);
        mockMvc.perform(authenticated(get("/api/dashboard/readiness"), auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeConsentCount").isNumber())
                .andExpect(jsonPath("$.eligibleConsentRequestCount").isNumber())
                .andExpect(jsonPath("$.successfulValidationCount").isNumber())
                .andExpect(jsonPath("$.completedValidationCount").isNumber())
                .andExpect(jsonPath("$.completeProvenanceCount").isNumber())
                .andExpect(jsonPath("$.eligibleProvenanceCount").isNumber())
                .andExpect(jsonPath("$.completeAuditTrailCount").isNumber())
                .andExpect(jsonPath("$.eligibleExchangeCount").isNumber())
                .andExpect(jsonPath("$.verifiedPackageCount").isNumber())
                .andExpect(jsonPath("$.integrityVerificationAttemptCount").isNumber())
                .andExpect(jsonPath("$.completeTransferCount").isNumber())
                .andExpect(jsonPath("$.codedTransferCount").isNumber())
                .andExpect(jsonPath("$.syntheticGeneratedResourceTypeCount").value(11))
                .andExpect(jsonPath("$.additionalValidatedResourceTypeCount").value(8))
                .andExpect(jsonPath("$.validatorHandledResourceTypeCount").value(19));
        mockMvc.perform(authenticated(get("/api/fhir/resource-types"), auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").exists())
                .andExpect(jsonPath("$[?(@ == 'Patient')]").exists())
                .andExpect(jsonPath("$[?(@ == 'Condition')]").exists());
        mockMvc.perform(authenticated(get("/api/fhir/resource-type-catalog"), auditorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.resourceType == 'Patient' && @.selectable == true)]").exists())
                .andExpect(jsonPath("$[?(@.resourceType == 'Procedure' && @.status == 'PLANNED')]").exists());
    }

    @Test
    void systemAuditorIsDeniedEveryExchangeMutationAndGenerationEndpoint() throws Exception {
        expectForbidden(post("/api/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validTransferRequest())), auditorToken);
        expectForbidden(post("/api/consents/consent-demo-001/decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"), auditorToken);
        expectForbidden(post("/api/consents/consent-demo-001/revoke"), auditorToken);
        expectForbidden(post("/api/transfers/transfer-demo-001/validate-and-deliver")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"useSynthetic\":true}"), auditorToken);
        expectForbidden(post("/api/transfers/transfer-demo-001/access"), auditorToken);
        expectForbidden(post("/api/fhir/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resourceType\":\"Bundle\",\"type\":\"collection\"}"), auditorToken);
        expectForbidden(get("/api/fhir/synthetic/patient-synthetic-001"), auditorToken);
    }

    @Test
    void facilityAndPatientRolesAreDeniedTheOtherRolesMutationEndpoints() throws Exception {
        expectForbidden(post("/api/consents/consent-demo-001/decision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}"), facilityToken);
        expectForbidden(post("/api/consents/consent-demo-001/revoke"), facilityToken);

        expectForbidden(post("/api/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validTransferRequest())), patientToken);
        expectForbidden(post("/api/transfers/transfer-demo-001/validate-and-deliver")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"useSynthetic\":true}"), patientToken);
        expectForbidden(post("/api/transfers/transfer-demo-001/access"), patientToken);
        expectForbidden(post("/api/fhir/validate")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"resourceType\":\"Bundle\",\"type\":\"collection\"}"), patientToken);
    }

    private Map<String, Object> validTransferRequest() {
        return Map.of(
                "patientId", "patient-synthetic-001",
                "recipientOrganizationId", "org-b",
                "purposeOfUse", "TREATMENT",
                "requestedResourceTypes", List.of("Patient", "Encounter", "Observation", "Condition"),
                "effectiveAt", Instant.now().minus(1, ChronoUnit.MINUTES).toString(),
                "expiresAt", Instant.now().plus(7, ChronoUnit.DAYS).toString(),
                "useSynthetic", true
        );
    }

    private String login(String email) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", DEMO_PASSWORD
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.path("token").asText();
    }

    private void expectOk(MockHttpServletRequestBuilder request, String token) throws Exception {
        mockMvc.perform(authenticated(request, token)).andExpect(status().isOk());
    }

    private void expectForbidden(MockHttpServletRequestBuilder request, String token) throws Exception {
        mockMvc.perform(authenticated(request, token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    private MockHttpServletRequestBuilder authenticated(
            MockHttpServletRequestBuilder request,
            String token
    ) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
}
