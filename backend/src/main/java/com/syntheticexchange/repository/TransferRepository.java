package com.syntheticexchange.repository;

import com.syntheticexchange.domain.TransferEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TransferRepository extends JpaRepository<TransferEntity, String> {
    Optional<TransferEntity> findByCorrelationId(String correlationId);

    Optional<TransferEntity> findByConsentId(String consentId);

    List<TransferEntity> findAllByOrderByCreatedAtDesc();

    List<TransferEntity> findByPatientIdOrderByCreatedAtDesc(String patientId);

    @Query("""
            select t from TransferEntity t
            where t.senderOrganization.id = :organizationId
               or t.recipientOrganization.id = :organizationId
            order by t.createdAt desc
            """)
    List<TransferEntity> findVisibleToOrganization(@Param("organizationId") String organizationId);
}
