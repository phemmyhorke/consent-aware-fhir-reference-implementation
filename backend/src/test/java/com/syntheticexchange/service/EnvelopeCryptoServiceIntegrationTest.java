package com.syntheticexchange.service;

import com.syntheticexchange.domain.ConsentEntity;
import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.KeyStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.PatientEntity;
import com.syntheticexchange.domain.PurposeOfUse;
import com.syntheticexchange.domain.TransferEntity;
import com.syntheticexchange.domain.TransferStatus;
import com.syntheticexchange.repository.ConsentRepository;
import com.syntheticexchange.repository.OrganizationKeyRepository;
import com.syntheticexchange.repository.OrganizationRepository;
import com.syntheticexchange.repository.PatientRepository;
import com.syntheticexchange.repository.TransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class EnvelopeCryptoServiceIntegrationTest {
    private static final String SYNTHETIC_BUNDLE =
            "{\"resourceType\":\"Bundle\",\"type\":\"collection\",\"id\":\"crypto-test\"}";

    @Autowired
    private EnvelopeCryptoService envelopeCryptoService;

    @Autowired
    private TransferRepository transferRepository;

    @Autowired
    private ConsentRepository consentRepository;

    @Autowired
    private PatientRepository patientRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationKeyRepository organizationKeyRepository;

    @Autowired
    private OrganizationKeyService organizationKeyService;

    private String senderId;
    private String recipientId;
    private String patientId;
    private String consentId;
    private String transferId;
    private TransferEntity transfer;

    @BeforeEach
    void createPersistedSyntheticTransfer() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        senderId = "test-crypto-sender-" + suffix;
        recipientId = "test-crypto-recipient-" + suffix;
        patientId = "test-crypto-patient-" + suffix;
        consentId = "test-crypto-consent-" + suffix;
        transferId = "test-crypto-transfer-" + suffix;

        OrganizationEntity sender = organization(senderId, "Synthetic Crypto Sender " + suffix);
        OrganizationEntity recipient = organization(recipientId, "Synthetic Crypto Recipient " + suffix);
        organizationRepository.saveAndFlush(sender);
        organizationRepository.saveAndFlush(recipient);

        PatientEntity patient = new PatientEntity();
        patient.setId(patientId);
        patient.setFhirPatientId(patientId);
        patient.setDisplayName("Synthetic Crypto Patient");
        patient.setDateOfBirth(LocalDate.of(1992, 2, 2));
        patient.setManagingOrganization(sender);
        patient.setSynthetic(true);
        patientRepository.saveAndFlush(patient);

        ConsentEntity consent = new ConsentEntity();
        consent.setId(consentId);
        consent.setPatient(patient);
        consent.setRequesterOrganization(sender);
        consent.setRecipientOrganization(recipient);
        consent.setPurpose(PurposeOfUse.TREATMENT);
        consent.setResourceTypes("Patient,Consent,Provenance");
        consent.setStatus(ConsentStatus.APPROVED);
        consent.setEffectiveAt(Instant.now().minusSeconds(60));
        consent.setExpiresAt(Instant.now().plusSeconds(3_600));
        consent.setDataPeriodStart(Instant.now().minusSeconds(31_536_000));
        consent.setDataPeriodEnd(Instant.now().minusSeconds(60));
        consent.setDecisionAt(Instant.now().minusSeconds(30));
        consent.setUpdatedAt(Instant.now().minusSeconds(30));
        consentRepository.saveAndFlush(consent);

        transfer = new TransferEntity();
        transfer.setId(transferId);
        transfer.setConsent(consent);
        transfer.setPatient(patient);
        transfer.setSenderOrganization(sender);
        transfer.setRecipientOrganization(recipient);
        transfer.setPurpose(PurposeOfUse.TREATMENT);
        transfer.setResourceTypes("Patient,Consent,Provenance");
        transfer.setStatus(TransferStatus.FHIR_VALIDATED);
        transfer.setCorrelationId("test-crypto-correlation-" + suffix);
        transfer.setExpiresAt(Instant.now().plusSeconds(3_600));
        transfer.setUpdatedAt(Instant.now());
        transfer = transferRepository.saveAndFlush(transfer);
    }

    @AfterEach
    void removePersistedSyntheticTransfer() {
        if (transferId != null) {
            transferRepository.findById(transferId).ifPresent(transferRepository::delete);
            transferRepository.flush();
        }
        deleteOrganizationKeys(senderId);
        deleteOrganizationKeys(recipientId);
        if (consentId != null) {
            consentRepository.findById(consentId).ifPresent(consentRepository::delete);
            consentRepository.flush();
        }
        if (patientId != null) {
            patientRepository.findById(patientId).ifPresent(patientRepository::delete);
            patientRepository.flush();
        }
        if (senderId != null) {
            organizationRepository.findById(senderId).ifPresent(organizationRepository::delete);
        }
        if (recipientId != null) {
            organizationRepository.findById(recipientId).ifPresent(organizationRepository::delete);
        }
        organizationRepository.flush();
    }

    @Test
    void encryptSignVerifyAndDecryptRoundTripSucceeds() throws Exception {
        TransferEntity sealed = envelopeCryptoService.encryptAndSign(transfer, SYNTHETIC_BUNDLE);

        assertNotNull(sealed.getCiphertext());
        assertNotNull(sealed.getWrappedKey());
        assertNotNull(sealed.getSignature());
        assertFalse(sealed.getCiphertext().contains("resourceType"));
        assertTrue(envelopeCryptoService.verifySignature(sealed));

        String opened = envelopeCryptoService.verifyAndDecrypt(sealed, recipientId);
        assertTrue(MessageDigest.isEqual(sha256(opened), sha256(SYNTHETIC_BUNDLE)));
    }

    @Test
    void tamperedCiphertextIsRejected() {
        TransferEntity sealed = envelopeCryptoService.encryptAndSign(transfer, SYNTHETIC_BUNDLE);
        sealed.setCiphertext(flipFirstBase64Character(sealed.getCiphertext()));
        transferRepository.saveAndFlush(sealed);

        EnvelopeVerificationException exception = assertThrows(
                EnvelopeVerificationException.class,
                () -> envelopeCryptoService.verifyAndDecrypt(sealed, recipientId)
        );

        assertTrue(exception.getMessage().toLowerCase().contains("signature"));
    }

    @Test
    void invalidSignatureIsRejectedBeforeWrappedKeyIsDecoded() {
        TransferEntity sealed = envelopeCryptoService.encryptAndSign(transfer, SYNTHETIC_BUNDLE);
        sealed.setSignature(Base64.getEncoder().encodeToString(new byte[256]));
        sealed.setWrappedKey("intentionally-not-base64");
        transferRepository.saveAndFlush(sealed);

        EnvelopeVerificationException exception = assertThrows(
                EnvelopeVerificationException.class,
                () -> envelopeCryptoService.verifyAndDecrypt(sealed, recipientId)
        );

        assertTrue(exception.getMessage().toLowerCase().contains("signature"));
    }

    @Test
    void organizationKeysRotateForNewUseAndExplicitRevocationBlocksKeyLoading() {
        var original = organizationKeyService.getOrCreateActiveKey(senderId);
        var replacement = organizationKeyService.rotateKey(senderId);

        assertNotEquals(original.getId(), replacement.getId());
        var retired = organizationKeyRepository.findById(original.getId()).orElseThrow();
        assertEquals(KeyStatus.RETIRED, retired.getStatus());
        assertNotNull(retired.getRotatedAt());
        assertDoesNotThrow(() -> organizationKeyService.loadPublicKey(original.getId(), senderId));
        assertDoesNotThrow(() -> organizationKeyService.loadPrivateKey(original.getId(), senderId));

        organizationKeyService.revokeKey(senderId, replacement.getId());
        var revoked = organizationKeyRepository.findById(replacement.getId()).orElseThrow();
        assertEquals(KeyStatus.REVOKED, revoked.getStatus());
        assertNotNull(revoked.getRevokedAt());
        assertThrows(CryptoOperationException.class,
                () -> organizationKeyService.loadPublicKey(replacement.getId(), senderId));
        assertThrows(CryptoOperationException.class,
                () -> organizationKeyService.loadPrivateKey(replacement.getId(), senderId));
    }

    private OrganizationEntity organization(String id, String name) {
        OrganizationEntity organization = new OrganizationEntity();
        organization.setId(id);
        organization.setName(name);
        organization.setFhirIdentifier("urn:test:" + id);
        organization.setActive(true);
        return organization;
    }

    private void deleteOrganizationKeys(String organizationId) {
        if (organizationId == null) {
            return;
        }
        organizationKeyRepository.deleteAll(
                organizationKeyRepository.findByOrganizationIdOrderByCreatedAtDesc(organizationId)
        );
        organizationKeyRepository.flush();
    }

    private String flipFirstBase64Character(String encoded) {
        char replacement = encoded.charAt(0) == 'A' ? 'B' : 'A';
        return replacement + encoded.substring(1);
    }

    private byte[] sha256(String value) throws NoSuchAlgorithmException {
        return MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8));
    }
}
