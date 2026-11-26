package com.smartschedule.backend.booking.repository;

import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepository extends JpaRepository<BookingEntity, UUID> {

    Optional<BookingEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM BookingEntity b WHERE b.id = :id AND b.organizationId = :organizationId")
    Optional<BookingEntity> findByIdAndOrganizationIdForUpdate(@Param("id") UUID id, @Param("organizationId") UUID organizationId);

    List<BookingEntity> findAllByCustomerUserIdOrderByStartTimeDesc(UUID customerUserId);

    @Query("SELECT b FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.professionalId = :professionalId " +
           "AND b.status IN :occupiedStatuses " +
           "AND b.startTime < :rangeEnd AND b.endTime > :rangeStart")
    List<BookingEntity> findOccupiedBookingsIntersecting(@Param("organizationId") UUID organizationId,
                                                        @Param("professionalId") UUID professionalId,
                                                        @Param("occupiedStatuses") Collection<BookingStatus> occupiedStatuses,
                                                        @Param("rangeStart") Instant rangeStart,
                                                        @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND (:professionalId IS NULL OR b.professionalId = :professionalId) " +
           "AND (:status IS NULL OR b.status = :status) " +
           "AND (:rangeStart IS NULL OR b.startTime >= :rangeStart) " +
           "AND (:rangeEnd IS NULL OR b.startTime < :rangeEnd) " +
           "ORDER BY b.startTime ASC")
    List<BookingEntity> findOrganizationBookings(@Param("organizationId") UUID organizationId,
                                                 @Param("professionalId") UUID professionalId,
                                                 @Param("status") BookingStatus status,
                                                 @Param("rangeStart") Instant rangeStart,
                                                 @Param("rangeEnd") Instant rangeEnd);
}
