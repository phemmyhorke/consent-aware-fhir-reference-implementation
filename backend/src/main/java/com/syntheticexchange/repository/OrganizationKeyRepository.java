package com.syntheticexchange.repository;

import com.syntheticexchange.domain.KeyStatus;
import com.syntheticexchange.domain.OrganizationKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrganizationKeyRepository extends JpaRepository<OrganizationKeyEntity, String> {
    Optional<OrganizationKeyEntity> findFirstByOrganizationIdAndStatusOrderByCreatedAtDesc(
            String organizationId,
            KeyStatus status
    );

    List<OrganizationKeyEntity> findByOrganizationIdOrderByCreatedAtDesc(String organizationId);
}
