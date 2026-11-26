package com.smartschedule.backend.booking.repository;

import com.smartschedule.backend.booking.entity.TimeOffEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface TimeOffRepository extends JpaRepository<TimeOffEntity, UUID> {

    List<TimeOffEntity> findAllByOrganizationIdAndProfessionalId(UUID organizationId, UUID professionalId);

    List<TimeOffEntity> findAllByOrganizationIdAndProfessionalIdOrderByStartDateTimeAsc(UUID organizationId, UUID professionalId);

    Optional<TimeOffEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Optional<TimeOffEntity> findByIdAndOrganizationIdAndProfessionalId(UUID id, UUID organizationId, UUID professionalId);

    void deleteByIdAndOrganizationId(UUID id, UUID organizationId);

    @Query("SELECT t FROM TimeOffEntity t WHERE t.organizationId = :organizationId " +
           "AND t.professionalId = :professionalId " +
           "AND t.startDateTime < :endTime AND t.endDateTime > :startTime")
    List<TimeOffEntity> findConflictingTimeOffs(@Param("organizationId") UUID organizationId,
                                                @Param("professionalId") UUID professionalId,
                                                @Param("startTime") Instant startTime,
                                                @Param("endTime") Instant endTime);
}
