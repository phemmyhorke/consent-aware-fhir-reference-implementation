package com.syntheticexchange.service;

import com.syntheticexchange.domain.KeyStatus;
import com.syntheticexchange.domain.OrganizationEntity;
import com.syntheticexchange.domain.OrganizationKeyEntity;
import com.syntheticexchange.repository.OrganizationKeyRepository;
import com.syntheticexchange.repository.OrganizationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class OrganizationKeyService {
    private static final int RSA_KEY_BITS = 2048;
    private static final int AES_KEY_BYTES = 32;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final OrganizationKeyRepository keyRepository;
    private final OrganizationRepository organizationRepository;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ReentrantLock mutationLock = new ReentrantLock(true);
    private final String configuredMasterKey;

    public OrganizationKeyService(
            OrganizationKeyRepository keyRepository,
            OrganizationRepository organizationRepository,
            PlatformTransactionManager transactionManager,
            @Value("${app.security.master-key}") String configuredMasterKey
    ) {
        this.keyRepository = keyRepository;
        this.organizationRepository = organizationRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.configuredMasterKey = configuredMasterKey == null ? "" : configuredMasterKey.trim();
    }

    public OrganizationKeyEntity getOrCreateActiveKey(String organizationId) {
        requireIdentifier(organizationId, "organizationId");
        mutationLock.lock();
        try {
            return Objects.requireNonNull(transactionTemplate.execute(status ->
                    keyRepository.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(
                                    organizationId,
                                    KeyStatus.ACTIVE
                            )
                            .orElseGet(() -> createKey(organizationId))
            ));
        } finally {
            mutationLock.unlock();
        }
    }

    public OrganizationKeyEntity rotateKey(String organizationId) {
        requireIdentifier(organizationId, "organizationId");
        mutationLock.lock();
        try {
            return Objects.requireNonNull(transactionTemplate.execute(status -> {
                Instant now = Instant.now();
                keyRepository.findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(
                        organizationId,
                        KeyStatus.ACTIVE
                ).ifPresent(current -> {
                    current.setStatus(KeyStatus.RETIRED);
                    current.setRotatedAt(now);
                    keyRepository.save(current);
                });
                return createKey(organizationId);
            }));
        } finally {
            mutationLock.unlock();
        }
    }

    public void revokeKey(String organizationId, String keyId) {
        requireIdentifier(organizationId, "organizationId");
        requireIdentifier(keyId, "keyId");
        mutationLock.lock();
        try {
            transactionTemplate.executeWithoutResult(status -> {
                OrganizationKeyEntity key = requireOwnedKey(keyId, organizationId);
                if (key.getStatus() != KeyStatus.REVOKED) {
                    key.setStatus(KeyStatus.REVOKED);
                    key.setRevokedAt(Instant.now());
                    keyRepository.save(key);
                }
            });
        } finally {
            mutationLock.unlock();
        }
    }

    @Transactional(readOnly = true)
    public PublicKey loadPublicKey(String keyId, String expectedOrganizationId) {
        OrganizationKeyEntity key = requireOwnedKey(keyId, expectedOrganizationId);
        requireNotRevoked(key);
        try {
            byte[] encoded = Base64.getDecoder().decode(key.getPublicKey());
            return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new CryptoOperationException("Stored organization public key is invalid", exception);
        }
    }

    @Transactional(readOnly = true)
    public PrivateKey loadPrivateKey(String keyId, String expectedOrganizationId) {
        OrganizationKeyEntity key = requireOwnedKey(keyId, expectedOrganizationId);
        requireNotRevoked(key);
        byte[] masterKey = masterKeyBytes();
        byte[] privateKeyBytes = null;
        try {
            byte[] iv = Base64.getDecoder().decode(key.getPrivateKeyIv());
            byte[] ciphertext = Base64.getDecoder().decode(key.getEncryptedPrivateKey());
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv)
            );
            cipher.updateAAD(keyAad(expectedOrganizationId, keyId));
            privateKeyBytes = cipher.doFinal(ciphertext);
            return KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(privateKeyBytes));
        } catch (GeneralSecurityException | IllegalArgumentException exception) {
            throw new CryptoOperationException("Stored organization private key could not be opened", exception);
        } finally {
            Arrays.fill(masterKey, (byte) 0);
            if (privateKeyBytes != null) {
                Arrays.fill(privateKeyBytes, (byte) 0);
            }
        }
    }

    private OrganizationKeyEntity createKey(String organizationId) {
        OrganizationEntity organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Organization was not found"));
        byte[] masterKey = masterKeyBytes();
        byte[] privateKeyBytes = null;
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(RSA_KEY_BITS, secureRandom);
            KeyPair keyPair = generator.generateKeyPair();
            String keyId = "key-" + UUID.randomUUID();
            privateKeyBytes = keyPair.getPrivate().getEncoded();
            byte[] iv = new byte[GCM_IV_BYTES];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(masterKey, "AES"),
                    new GCMParameterSpec(GCM_TAG_BITS, iv),
                    secureRandom
            );
            cipher.updateAAD(keyAad(organizationId, keyId));
            byte[] encryptedPrivateKey = cipher.doFinal(privateKeyBytes);

            OrganizationKeyEntity entity = new OrganizationKeyEntity();
            entity.setId(keyId);
            entity.setOrganization(organization);
            entity.setStatus(KeyStatus.ACTIVE);
            entity.setPublicKey(Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded()));
            entity.setEncryptedPrivateKey(Base64.getEncoder().encodeToString(encryptedPrivateKey));
            entity.setPrivateKeyIv(Base64.getEncoder().encodeToString(iv));
            entity.setAlgorithm("RSA-OAEP-256 + SHA256withRSA");
            entity.setCreatedAt(Instant.now());
            return keyRepository.saveAndFlush(entity);
        } catch (GeneralSecurityException exception) {
            throw new CryptoOperationException("Organization key generation failed", exception);
        } finally {
            Arrays.fill(masterKey, (byte) 0);
            if (privateKeyBytes != null) {
                Arrays.fill(privateKeyBytes, (byte) 0);
            }
        }
    }

    private OrganizationKeyEntity requireOwnedKey(String keyId, String organizationId) {
        requireIdentifier(keyId, "keyId");
        requireIdentifier(organizationId, "expectedOrganizationId");
        OrganizationKeyEntity key = keyRepository.findById(keyId)
                .orElseThrow(() -> new CryptoOperationException("Organization key was not found"));
        if (!organizationId.equals(key.getOrganization().getId())) {
            throw new CryptoOperationException("Organization key ownership check failed");
        }
        return key;
    }

    private void requireNotRevoked(OrganizationKeyEntity key) {
        if (key.getStatus() == KeyStatus.REVOKED) {
            throw new CryptoOperationException("Organization key has been revoked");
        }
    }

    private byte[] masterKeyBytes() {
        if (configuredMasterKey.isBlank()) {
            throw new CryptoOperationException("APP_MASTER_KEY is required for key operations");
        }
        String encoded = configuredMasterKey.startsWith("base64:")
                ? configuredMasterKey.substring("base64:".length())
                : configuredMasterKey;
        try {
            byte[] decoded = Base64.getDecoder().decode(encoded);
            if (decoded.length != AES_KEY_BYTES) {
                Arrays.fill(decoded, (byte) 0);
                throw new CryptoOperationException("APP_MASTER_KEY must decode to exactly 32 bytes");
            }
            return decoded;
        } catch (IllegalArgumentException exception) {
            throw new CryptoOperationException("APP_MASTER_KEY must be Base64 encoded", exception);
        }
    }

    private byte[] keyAad(String organizationId, String keyId) {
        return ("synthetic-exchange|organization-key|" + organizationId + "|" + keyId)
                .getBytes(StandardCharsets.UTF_8);
    }

    private void requireIdentifier(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
    }
}
