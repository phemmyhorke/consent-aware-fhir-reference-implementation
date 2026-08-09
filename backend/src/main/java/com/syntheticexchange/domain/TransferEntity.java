package com.syntheticexchange.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "transfers")
@Getter
@Setter
@NoArgsConstructor
public class TransferEntity {
    @Id
    @Column(length = 64)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consent_id", nullable = false)
    private ConsentEntity consent;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientEntity patient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_organization_id", nullable = false)
    private OrganizationEntity senderOrganization;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_organization_id", nullable = false)
    private OrganizationEntity recipientOrganization;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 128)
    private PurposeOfUse purpose;

    @Column(name = "resource_types", nullable = false, length = 512)
    private String resourceTypes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TransferStatus status = TransferStatus.REQUESTED;

    @Column(name = "bundle_hash", length = 128)
    private String bundleHash;

    @Column(columnDefinition = "text")
    private String ciphertext;

    @Column(name = "payload_iv", length = 64)
    private String payloadIv;

    @Column(name = "wrapped_key", columnDefinition = "text")
    private String wrappedKey;

    @Column(columnDefinition = "text")
    private String signature;

    @Column(name = "sender_key_id", length = 64)
    private String senderKeyId;

    @Column(name = "recipient_key_id", length = 64)
    private String recipientKeyId;

    @Column(name = "correlation_id", nullable = false, unique = true, length = 128)
    private String correlationId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "accessed_at")
    private Instant accessedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
