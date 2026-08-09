package com.syntheticexchange.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(AuthenticationIntegrationTest.FacilityProbeConfiguration.class)
class AuthenticationIntegrationTest {
    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String ME_PATH = "/api/auth/me";
    private static final String FACILITY_PROBE_PATH = "/api/test/facility-only";
    private static final String DEMO_PASSWORD = "demo-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void loginSucceedsForExactSeededFacilityAccount() throws Exception {
        MvcResult result = mockMvc.perform(post(LOGIN_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("facility.a@synthetic.example", DEMO_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.user.id").value("user-facility-a"))
                .andExpect(jsonPath("$.user.email").value("facility.a@synthetic.example"))
                .andExpect(jsonPath("$.user.displayName").value("Facility A Clinician"))
                .andExpect(jsonPath("$.user.role").value("FACILITY_USER"))
                .andExpect(jsonPath("$.user.organizationId").value("org-a"))
                .andExpect(jsonPath("$.user.organizationName").value("Synthetic General Hospital A"))
                .andExpect(jsonPath("$.user.patientId").value((Object) null))
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asText();
        assertThat(token).isNotBlank();
        assertThat(token.split("\\.")).hasSize(3);
    }

    @Test
    void loopbackViteOriginCanPreflightLogin() throws Exception {
        mockMvc.perform(options(LOGIN_PATH)
                        .header(HttpHeaders.ORIGIN, "http://127.0.0.1:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN,
                        "http://127.0.0.1:5173"
                ));
    }

    @Test
    void openApiPublishesConsentAwarePrototypeTitle() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.info.title")
                        .value("Consent-Aware FHIR Exchange Prototype"));
    }

    @Test
    void loginRejectsWrongPasswordWithJson401() throws Exception {
        mockMvc.perform(post(LOGIN_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson("facility.a@synthetic.example", "incorrect-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.correlationId").isString())
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    void meRejectsMissingJwtWithJson401() throws Exception {
        mockMvc.perform(get(ME_PATH).header("X-Correlation-ID", "test-missing-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("X-Correlation-ID", "test-missing-jwt"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"))
                .andExpect(jsonPath("$.correlationId").value("test-missing-jwt"));
    }

    @Test
    void meRejectsMalformedJwtWithJson401() throws Exception {
        mockMvc.perform(get(ME_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer malformed-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void meRejectsWellFormedJwtWithInvalidSignature() throws Exception {
        Instant now = Instant.now();
        String incorrectlySignedToken = Jwts.builder()
                .issuer("synthetic-fhir-exchange")
                .subject("user-facility-a")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(Keys.hmacShaKeyFor(
                        "different-test-signing-key-that-is-at-least-32-bytes"
                                .getBytes(StandardCharsets.UTF_8)
                ))
                .compact();

        mockMvc.perform(get(ME_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(incorrectlySignedToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("AUTHENTICATION_REQUIRED"));
    }

    @Test
    void facilityTokenReturnsDatabaseDerivedRoleAndOrganizationIdentity() throws Exception {
        String token = loginAndExtractToken("facility.a@synthetic.example");

        mockMvc.perform(get(ME_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-facility-a"))
                .andExpect(jsonPath("$.role").value("FACILITY_USER"))
                .andExpect(jsonPath("$.organizationId").value("org-a"))
                .andExpect(jsonPath("$.organizationName").value("Synthetic General Hospital A"))
                .andExpect(jsonPath("$.patientId").value((Object) null));
    }

    @Test
    void patientTokenReturnsDatabaseDerivedRoleAndPatientIdentity() throws Exception {
        String token = loginAndExtractToken("patient@synthetic.example");

        mockMvc.perform(get(ME_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value("user-patient"))
                .andExpect(jsonPath("$.email").value("patient@synthetic.example"))
                .andExpect(jsonPath("$.displayName").value("Alex Morgan (Synthetic)"))
                .andExpect(jsonPath("$.role").value("PATIENT"))
                .andExpect(jsonPath("$.organizationId").value((Object) null))
                .andExpect(jsonPath("$.organizationName").value((Object) null))
                .andExpect(jsonPath("$.patientId").value("patient-synthetic-001"));
    }

    @Test
    void auditorTokenReturnsReadOnlyDatabaseDerivedIdentityWithoutPatientOrOrganizationScope() throws Exception {
        String token = loginAndExtractToken("auditor@synthetic.example");

        mockMvc.perform(get(ME_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-system-auditor"))
                .andExpect(jsonPath("$.email").value("auditor@synthetic.example"))
                .andExpect(jsonPath("$.displayName").value("Synthetic Exchange Auditor"))
                .andExpect(jsonPath("$.role").value("SYSTEM_AUDITOR"))
                .andExpect(jsonPath("$.organizationId").value((Object) null))
                .andExpect(jsonPath("$.organizationName").value((Object) null))
                .andExpect(jsonPath("$.patientId").value((Object) null));
    }

    @Test
    void patientTokenCannotInvokeFacilityOnlyMethod() throws Exception {
        String patientToken = loginAndExtractToken("patient@synthetic.example");

        mockMvc.perform(get(FACILITY_PROBE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(patientToken)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().exists("X-Correlation-ID"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void facilityTokenCanInvokeFacilityOnlyMethod() throws Exception {
        String facilityToken = loginAndExtractToken("facility.a@synthetic.example");

        mockMvc.perform(get(FACILITY_PROBE_PATH)
                        .header(HttpHeaders.AUTHORIZATION, bearer(facilityToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allowed").value(true));
    }

    private String loginAndExtractToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post(LOGIN_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginJson(email, DEMO_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asText();
        assertThat(token).isNotBlank();
        return token;
    }

    private String loginJson(String email, String password) throws Exception {
        return objectMapper.writeValueAsString(Map.of("email", email, "password", password));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FacilityProbeConfiguration {
        @Bean
        FacilityProbeController facilityProbeController() {
            return new FacilityProbeController();
        }
    }

    @RestController
    @RequestMapping("/api/test")
    static class FacilityProbeController {
        @GetMapping("/facility-only")
        @PreAuthorize("hasRole('FACILITY_USER')")
        Map<String, Boolean> facilityOnly() {
            return Map.of("allowed", true);
        }
    }
}
