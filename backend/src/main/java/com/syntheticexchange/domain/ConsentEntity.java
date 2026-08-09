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
@Table(name = "consents")
@Getter
@Setter
@NoArgsConstructor
public class ConsentEntity {
    @Id
    @Column(length = 64)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientEntity patient;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_organization_id", nullable = false)
    private OrganizationEntity requesterOrganization;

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
    private ConsentStatus status = ConsentStatus.PENDING;

    @Column(name = "effective_at", nullable = false)
    private Instant effectiveAt = Instant.now();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "data_period_start", nullable = false)
    private Instant dataPeriodStart;

    @Column(name = "data_period_end", nullable = false)
    private Instant dataPeriodEnd;

    @Column(name = "decision_at")
    private Instant decisionAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
