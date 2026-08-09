package com.syntheticexchange.repository;

import com.syntheticexchange.domain.ConsentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ConsentRepository extends JpaRepository<ConsentEntity, String> {
    List<ConsentEntity> findAllByOrderByCreatedAtDesc();

    List<ConsentEntity> findByPatientIdOrderByCreatedAtDesc(String patientId);

    @Query("""
            select c from ConsentEntity c
            where c.requesterOrganization.id = :organizationId
               or c.recipientOrganization.id = :organizationId
            order by c.createdAt desc
            """)
    List<ConsentEntity> findVisibleToOrganization(@Param("organizationId") String organizationId);
}
