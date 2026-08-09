package com.syntheticexchange.repository;

import com.syntheticexchange.domain.AuditRecordEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AuditRecordRepository extends JpaRepository<AuditRecordEntity, Long> {
    Optional<AuditRecordEntity> findTopByOrderBySequenceDesc();

    List<AuditRecordEntity> findByCorrelationIdOrderBySequenceAsc(String correlationId);

    List<AuditRecordEntity> findByTargetTypeAndTargetIdOrderBySequenceAsc(String targetType, String targetId);

    List<AuditRecordEntity> findAllByOrderBySequenceAsc();
}
