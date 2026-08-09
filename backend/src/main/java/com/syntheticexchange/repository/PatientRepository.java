package com.syntheticexchange.repository;

import com.syntheticexchange.domain.PatientEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<PatientEntity, String> {
    List<PatientEntity> findAllByOrderByDisplayNameAsc();

    List<PatientEntity> findByManagingOrganizationIdOrderByDisplayNameAsc(String organizationId);

    Optional<PatientEntity> findByIdAndManagingOrganizationId(String id, String organizationId);
}
