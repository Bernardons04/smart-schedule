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

    List<BookingEntity> findAllByOrganizationId(UUID organizationId);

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

    // ─── Analytics & Metrics Aggregations ──────────────────────────────────────

    @Query("SELECT COUNT(b) FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND (:professionalId IS NULL OR b.professionalId = :professionalId) " +
           "AND b.status = 'CONFIRMED' AND b.endTime < :now")
    long countPendingCompletionBookings(@Param("organizationId") UUID organizationId,
                                        @Param("professionalId") UUID professionalId,
                                        @Param("now") Instant now);

    @Query("SELECT b.status AS status, COUNT(b) AS count, " +
           "COALESCE(SUM(CASE WHEN b.status = 'COMPLETED' THEN b.priceCentsSnapshot ELSE 0 END), 0) AS sumPriceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND (:professionalId IS NULL OR b.professionalId = :professionalId) " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.status")
    List<StatusAggregateProjection> aggregateStatusMetrics(@Param("organizationId") UUID organizationId,
                                                           @Param("professionalId") UUID professionalId,
                                                           @Param("rangeStart") Instant rangeStart,
                                                           @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b.serviceId AS serviceId, b.serviceNameSnapshot AS serviceName, " +
           "COUNT(b) AS completedCount, COALESCE(SUM(b.priceCentsSnapshot), 0) AS revenueCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND (:professionalId IS NULL OR b.professionalId = :professionalId) " +
           "AND b.status = 'COMPLETED' " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.serviceId, b.serviceNameSnapshot " +
           "ORDER BY COUNT(b) DESC, COALESCE(SUM(b.priceCentsSnapshot), 0) DESC")
    List<TopServiceAggregateProjection> aggregateTopServices(@Param("organizationId") UUID organizationId,
                                                             @Param("professionalId") UUID professionalId,
                                                             @Param("rangeStart") Instant rangeStart,
                                                             @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b.startTime AS startTime, b.priceCentsSnapshot AS priceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND (:professionalId IS NULL OR b.professionalId = :professionalId) " +
           "AND b.status = 'COMPLETED' " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "ORDER BY b.startTime ASC")
    List<DailyCompletedAggregateProjection> findCompletedBookingsForTimeline(@Param("organizationId") UUID organizationId,
                                                                             @Param("professionalId") UUID professionalId,
                                                                             @Param("rangeStart") Instant rangeStart,
                                                                             @Param("rangeEnd") Instant rangeEnd);
}
