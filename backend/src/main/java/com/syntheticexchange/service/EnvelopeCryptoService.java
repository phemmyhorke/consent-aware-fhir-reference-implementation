package com.syntheticexchange.service;

import com.syntheticexchange.domain.ConsentStatus;
import com.syntheticexchange.domain.OrganizationKeyEntity;
import com.syntheticexchange.domain.TransferEntity;
import com.syntheticexchange.domain.TransferStatus;
import com.syntheticexchange.repository.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.MGF1ParameterSpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;

@Service
public class EnvelopeCryptoService {
    private static final int AES_KEY_BITS = 256;
    private static final int AES_KEY_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final String ENVELOPE_VERSION = "synthetic-exchange-envelope-v1";
    private static final OAEPParameterSpec OAEP_SHA_256 = new OAEPParameterSpec(
            "SHA-256",
            "MGF1",
            MGF1ParameterSpec.SHA256,
            PSource.PSpecified.DEFAULT
    );

    private final OrganizationKeyService organizationKeyService;
    private final TransferRepository transferRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public EnvelopeCryptoService(
            OrganizationKeyService organizationKeyService,
            TransferRepository transferRepository
    ) {
        this.organizationKeyService = organizationKeyService;
        this.transferRepository = transferRepository;
    }

    @Transactional
    public TransferEntity encryptAndSign(TransferEntity transfer, String bundleJson) {
        Objects.requireNonNull(transfer, "transfer is required");
        requireText(bundleJson, "bundleJson");
        TransferEntity managed = requirePersistedTransfer(transfer);
        ensureEncryptable(managed);

        String senderOrganizationId = managed.getSenderOrganization().getId();
        String recipientOrganizationId = managed.getRecipientOrganization().getId();
        OrganizationKeyEntity senderKey = organizationKeyService
                .getOrCreateActiveKey(senderOrganizationId);
        OrganizationKeyEntity recipientKey = organizationKeyService
                .getOrCreateActiveKey(recipientOrganizationId);

        byte[] plaintext = bundleJson.getBytes(StandardCharsets.UTF_8);
        byte[] aesKeyBytes = null;
        try {
            KeyGenerator keyGenerator = KeyGenerator.getInstance("AES");
            keyGenerator.init(AES_KEY_BITS, secureRandom);
            SecretKey aesKey = keyGenerator.generateKey();
            aesKeyBytes = aesKey.getEncoded();

            byte[] iv = new byte[GCM_IV_BYTES];
            secureRandom.nextBytes(iv);
            Cipher aesCipher = Cipher.getInstance("AES/GCM/NoPadding");
            aesCipher.init(
                    Cipher.ENCRYPT_MODE,
                    aesKey,
                    new GCMParameterSpec(GCM_TAG_BITS, iv),
                    secureRandom
            );
            aesCipher.updateAAD(envelopeAad(managed));
            byte[] ciphertext = aesCipher.doFinal(plaintext);

            PublicKey recipientPublicKey = organizationKeyService.loadPublicKey(
                    recipientKey.getId(),
                    recipientOrganizationId
            );
            Cipher wrapCipher = rsaOaepCipher(Cipher.ENCRYPT_MODE, recipientPublicKey);
            byte[] wrappedKey = wrapCipher.doFinal(aesKeyBytes);

            managed.setBundleHash(sha256Hex(plaintext));
            managed.setCiphertext(Base64.getEncoder().encodeToString(ciphertext));
            managed.setPayloadIv(Base64.getEncoder().encodeToString(iv));
            managed.setWrappedKey(Base64.getEncoder().encodeToString(wrappedKey));
            managed.setSenderKeyId(senderKey.getId());
            managed.setRecipientKeyId(recipientKey.getId());

            PrivateKey senderPrivateKey = organizationKeyService.loadPrivateKey(
                    senderKey.getId(),
                    senderOrganizationId
            );
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(senderPrivateKey, secureRandom);
            signer.update(canonicalPackage(managed));
            managed.setSignature(Base64.getEncoder().encodeToString(signer.sign()));
            managed.setStatus(TransferStatus.ENCRYPTED);
            managed.setUpdatedAt(Instant.now());
            return transferRepository.save(managed);
        } catch (GeneralSecurityException exception) {
            throw new CryptoOperationException("FHIR envelope encryption failed", exception);
        } finally {
            Arrays.fill(plaintext, (byte) 0);
            if (aesKeyBytes != null) {
                Arrays.fill(aesKeyBytes, (byte) 0);
            }
        }
    }

    @Transactional(readOnly = true)
    public String verifyAndDecrypt(
            TransferEntity transfer,
            String expectedRecipientOrganizationId
    ) {
        requireText(expectedRecipientOrganizationId, "expectedRecipientOrganizationId");
        TransferEntity managed = requirePersistedTransfer(transfer);
        if (!expectedRecipientOrganizationId.equals(managed.getRecipientOrganization().getId())) {
            throw new EnvelopeVerificationException("Recipient organization is not authorized for this envelope");
        }
        requireCompleteEnvelope(managed);

        // Authenticity is checked before the wrapped key or ciphertext is decrypted.
        if (!verifySignatureInternal(managed)) {
            throw new EnvelopeVerificationException("FHIR envelope signature verification failed");
        }

        byte[] unwrappedKey = null;
        byte[] plaintext = null;
        try {
            PrivateKey recipientPrivateKey = organizationKeyService.loadPrivateKey(
                    managed.getRecipientKeyId(),
                    expectedRecipientOrganizationId
            );
            Cipher unwrapCipher = rsaOaepCipher(Cipher.DECRYPT_MODE, recipientPrivateKey);
            unwrappedKey = unwrapCipher.doFinal(Base64.getDecoder().decode(managed.getWrappedKey()));
            if (unwrappedKey.length != AES_KEY_BYTES) {
                throw new EnvelopeVerificationException("FHIR envelope key length is invalid");
            }

            byte[] iv = Base64.getDecoder().decode(managed.getPayloadIv());
            byte[] ciphertext = Base64.getDecoder().decode(managed.getCiphertext());
            Cipher aesCipher = Cipher.getInstance("AES/GCM/NoPadding");
            aesCipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(unwrappedKey, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv)
            );
            aesCipher.updateAAD(envelopeAad(managed));
            plaintext = aesCipher.doFinal(ciphertext);

            String calculatedHash = sha256Hex(plaintext);
            if (!MessageDigest.isEqual(
                    calculatedHash.getBytes(StandardCharsets.US_ASCII),
                    managed.getBundleHash().getBytes(StandardCharsets.US_ASCII)
            )) {
                throw new EnvelopeVerificationException("FHIR envelope content hash verification failed");
            }
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (EnvelopeVerificationException exception) {
            throw exception;
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new EnvelopeVerificationException("FHIR envelope integrity verification failed", exception);
        } finally {
            if (unwrappedKey != null) {
                Arrays.fill(unwrappedKey, (byte) 0);
            }
            if (plaintext != null) {
                Arrays.fill(plaintext, (byte) 0);
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean verifySignature(TransferEntity transfer) {
        try {
            TransferEntity managed = requirePersistedTransfer(transfer);
            requireCompleteEnvelope(managed);
            return verifySignatureInternal(managed);
        } catch (CryptoOperationException | IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean verifySignatureInternal(TransferEntity transfer) {
        try {
            PublicKey senderPublicKey = organizationKeyService.loadPublicKey(
                    transfer.getSenderKeyId(),
                    transfer.getSenderOrganization().getId()
            );
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(senderPublicKey);
            verifier.update(canonicalPackage(transfer));
            return verifier.verify(Base64.getDecoder().decode(transfer.getSignature()));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            return false;
        }
    }

    private TransferEntity requirePersistedTransfer(TransferEntity transfer) {
        Objects.requireNonNull(transfer, "transfer is required");
        requireText(transfer.getId(), "transfer.id");
        return transferRepository.findById(transfer.getId())
                .orElseThrow(() -> new IllegalArgumentException("Transfer was not found"));
    }

    private void ensureEncryptable(TransferEntity transfer) {
        if (transfer.getConsent().getStatus() != ConsentStatus.APPROVED) {
            throw new IllegalStateException("An approved consent is required before encryption");
        }
        Instant now = Instant.now();
        if (!transfer.getExpiresAt().isAfter(now)
                || !transfer.getConsent().getExpiresAt().isAfter(now)) {
            throw new IllegalStateException("Transfer or consent has expired");
        }
        if (transfer.getStatus() == TransferStatus.DENIED
                || transfer.getStatus() == TransferStatus.REVOKED
                || transfer.getStatus() == TransferStatus.EXPIRED
                || transfer.getStatus() == TransferStatus.DELIVERED
                || transfer.getStatus() == TransferStatus.ACCESSED) {
            throw new IllegalStateException("Transfer state does not permit encryption");
        }
    }

    private void requireCompleteEnvelope(TransferEntity transfer) {
        requireText(transfer.getBundleHash(), "bundleHash");
        requireText(transfer.getCiphertext(), "ciphertext");
        requireText(transfer.getPayloadIv(), "payloadIv");
        requireText(transfer.getWrappedKey(), "wrappedKey");
        requireText(transfer.getSenderKeyId(), "senderKeyId");
        requireText(transfer.getRecipientKeyId(), "recipientKeyId");
        requireText(transfer.getSignature(), "signature");
    }

    private Cipher rsaOaepCipher(int mode, java.security.Key key) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding");
        cipher.init(mode, key, OAEP_SHA_256, secureRandom);
        return cipher;
    }

    private byte[] envelopeAad(TransferEntity transfer) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                writeField(output, ENVELOPE_VERSION);
                writeField(output, transfer.getId());
                writeField(output, transfer.getCorrelationId());
                writeField(output, transfer.getSenderOrganization().getId());
                writeField(output, transfer.getRecipientOrganization().getId());
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new CryptoOperationException("FHIR envelope metadata encoding failed", exception);
        }
    }

    private byte[] canonicalPackage(TransferEntity transfer) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(bytes)) {
                writeField(output, ENVELOPE_VERSION);
                writeField(output, transfer.getId());
                writeField(output, transfer.getCorrelationId());
                writeField(output, transfer.getSenderOrganization().getId());
                writeField(output, transfer.getRecipientOrganization().getId());
                writeField(output, transfer.getSenderKeyId());
                writeField(output, transfer.getRecipientKeyId());
                writeField(output, transfer.getBundleHash());
                writeField(output, transfer.getPayloadIv());
                writeField(output, transfer.getWrappedKey());
                writeField(output, transfer.getCiphertext());
            }
            return bytes.toByteArray();
        } catch (IOException exception) {
            throw new CryptoOperationException("FHIR envelope canonicalization failed", exception);
        }
    }

    private void writeField(DataOutputStream output, String value) throws IOException {
        byte[] encoded = Objects.requireNonNull(value, "canonical field is required")
                .getBytes(StandardCharsets.UTF_8);
        output.writeInt(encoded.length);
        output.write(encoded);
    }

    private String sha256Hex(byte[] input) throws GeneralSecurityException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
    }

    private void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
