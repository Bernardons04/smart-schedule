package com.smartschedule.backend.catalog.repository;

import com.smartschedule.backend.catalog.entity.ProfessionalServiceEntity;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ProfessionalServiceRepository extends JpaRepository<ProfessionalServiceEntity, ProfessionalServiceId> {

    List<ProfessionalServiceEntity> findAllByProfessionalId(UUID professionalId);

    List<ProfessionalServiceEntity> findAllByProfessionalIdAndOrganizationId(UUID professionalId, UUID organizationId);

    List<ProfessionalServiceEntity> findAllByServiceId(UUID serviceId);

    List<ProfessionalServiceEntity> findAllByOrganizationId(UUID organizationId);

    @Query("SELECT ps.serviceId FROM ProfessionalServiceEntity ps WHERE ps.professionalId = :professionalId AND ps.organizationId = :organizationId")
    List<UUID> findServiceIdsByProfessionalIdAndOrganizationId(@Param("professionalId") UUID professionalId,
                                                              @Param("organizationId") UUID organizationId);

    @Query("SELECT ps.professionalId FROM ProfessionalServiceEntity ps WHERE ps.serviceId = :serviceId AND ps.organizationId = :organizationId")
    List<UUID> findProfessionalIdsByServiceIdAndOrganizationId(@Param("serviceId") UUID serviceId,
                                                              @Param("organizationId") UUID organizationId);

    @Query("""
        SELECT COUNT(ps) > 0
        FROM ProfessionalServiceEntity ps
        JOIN ServiceEntity s ON ps.serviceId = s.id AND ps.organizationId = s.organizationId
        WHERE ps.professionalId = :professionalId
          AND ps.organizationId = :organizationId
          AND s.isActive = true
    """)
    boolean hasActiveServiceAssociated(@Param("professionalId") UUID professionalId,
                                       @Param("organizationId") UUID organizationId);

    void deleteAllByProfessionalIdAndOrganizationId(UUID professionalId, UUID organizationId);
}
