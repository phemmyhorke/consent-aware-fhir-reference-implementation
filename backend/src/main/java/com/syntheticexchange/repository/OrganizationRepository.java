package com.syntheticexchange.repository;

import com.syntheticexchange.domain.OrganizationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrganizationRepository extends JpaRepository<OrganizationEntity, String> {
    List<OrganizationEntity> findByActiveTrueOrderByNameAsc();
}
