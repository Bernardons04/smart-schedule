package com.smartschedule.backend.catalog.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;

@Repository
public interface WorkingHourRepository extends JpaRepository<WorkingHourEntity, UUID> {

    List<WorkingHourEntity> findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(UUID professionalId);

    boolean existsByProfessionalId(UUID professionalId);

    @Query("SELECT COUNT(w) FROM WorkingHourEntity w WHERE w.professionalId = :professionalId")
    long countByProfessionalId(@Param("professionalId") UUID professionalId);

    void deleteAllByProfessionalId(UUID professionalId);
}
