package com.smartschedule.backend.organization.repository;

import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProfessionalRepository extends JpaRepository<ProfessionalEntity, UUID> {

    List<ProfessionalEntity> findAllByOrganizationId(UUID organizationId);

    Optional<ProfessionalEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<ProfessionalEntity> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProfessionalEntity p WHERE p.id = :professionalId AND p.organizationId = :organizationId")
    Optional<ProfessionalEntity> findByIdAndOrganizationIdForUpdate(@Param("professionalId") UUID professionalId,
                                                                   @Param("organizationId") UUID organizationId);
}
