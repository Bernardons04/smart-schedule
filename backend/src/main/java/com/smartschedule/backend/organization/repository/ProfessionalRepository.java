package com.smartschedule.backend.organization.repository;

import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProfessionalRepository extends JpaRepository<ProfessionalEntity, UUID> {

    Optional<ProfessionalEntity> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
}
