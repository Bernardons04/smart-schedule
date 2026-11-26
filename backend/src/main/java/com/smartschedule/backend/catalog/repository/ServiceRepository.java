package com.smartschedule.backend.catalog.repository;

import com.smartschedule.backend.catalog.entity.ServiceEntity;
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
public interface ServiceRepository extends JpaRepository<ServiceEntity, UUID> {

    List<ServiceEntity> findAllByOrganizationId(UUID organizationId);

    List<ServiceEntity> findAllByOrganizationIdAndIsActiveTrue(UUID organizationId);

    Optional<ServiceEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ServiceEntity s WHERE s.id = :serviceId AND s.organizationId = :organizationId")
    Optional<ServiceEntity> findByIdAndOrganizationIdForUpdate(@Param("serviceId") UUID serviceId,
                                                               @Param("organizationId") UUID organizationId);
}
