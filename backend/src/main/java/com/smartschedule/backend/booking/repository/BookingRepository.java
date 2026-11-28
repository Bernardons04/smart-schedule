package com.smartschedule.backend.booking.repository;

import com.smartschedule.backend.booking.dto.TopServiceMetricsDto;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface BookingRepository extends JpaRepository<BookingEntity, UUID>, JpaSpecificationExecutor<BookingEntity> {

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

    // ─── Analytics & Metrics Aggregations ──────────────────────────────────────

    @Query("SELECT COUNT(b) FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.status = 'CONFIRMED' AND b.endTime < :now")
    long countPendingCompletionBookings(@Param("organizationId") UUID organizationId,
                                        @Param("now") Instant now);

    @Query("SELECT COUNT(b) FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.professionalId = :professionalId " +
           "AND b.status = 'CONFIRMED' AND b.endTime < :now")
    long countPendingCompletionBookingsByProfessional(@Param("organizationId") UUID organizationId,
                                                      @Param("professionalId") UUID professionalId,
                                                      @Param("now") Instant now);

    @Query("SELECT b.status AS status, COUNT(b) AS count, " +
           "COALESCE(SUM(CASE WHEN b.status = 'COMPLETED' THEN b.priceCentsSnapshot ELSE 0 END), 0) AS sumPriceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.status")
    List<StatusAggregateProjection> aggregateStatusMetrics(@Param("organizationId") UUID organizationId,
                                                           @Param("rangeStart") Instant rangeStart,
                                                           @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b.status AS status, COUNT(b) AS count, " +
           "COALESCE(SUM(CASE WHEN b.status = 'COMPLETED' THEN b.priceCentsSnapshot ELSE 0 END), 0) AS sumPriceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.professionalId = :professionalId " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.status")
    List<StatusAggregateProjection> aggregateStatusMetricsByProfessional(@Param("organizationId") UUID organizationId,
                                                                          @Param("professionalId") UUID professionalId,
                                                                          @Param("rangeStart") Instant rangeStart,
                                                                          @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT new com.smartschedule.backend.booking.dto.TopServiceMetricsDto(" +
           "b.serviceId, b.serviceNameSnapshot, COUNT(b), COALESCE(SUM(b.priceCentsSnapshot), 0L)) " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.status = com.smartschedule.backend.booking.entity.BookingStatus.COMPLETED " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.serviceId, b.serviceNameSnapshot " +
           "ORDER BY COUNT(b) DESC, COALESCE(SUM(b.priceCentsSnapshot), 0L) DESC")
    List<TopServiceMetricsDto> aggregateTopServices(@Param("organizationId") UUID organizationId,
                                                    @Param("rangeStart") Instant rangeStart,
                                                    @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT new com.smartschedule.backend.booking.dto.TopServiceMetricsDto(" +
           "b.serviceId, b.serviceNameSnapshot, COUNT(b), COALESCE(SUM(b.priceCentsSnapshot), 0L)) " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.professionalId = :professionalId " +
           "AND b.status = com.smartschedule.backend.booking.entity.BookingStatus.COMPLETED " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "GROUP BY b.serviceId, b.serviceNameSnapshot " +
           "ORDER BY COUNT(b) DESC, COALESCE(SUM(b.priceCentsSnapshot), 0L) DESC")
    List<TopServiceMetricsDto> aggregateTopServicesByProfessional(@Param("organizationId") UUID organizationId,
                                                                   @Param("professionalId") UUID professionalId,
                                                                   @Param("rangeStart") Instant rangeStart,
                                                                   @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b.startTime AS startTime, b.priceCentsSnapshot AS priceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.status = 'COMPLETED' " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "ORDER BY b.startTime ASC")
    List<DailyCompletedAggregateProjection> findCompletedBookingsForTimeline(@Param("organizationId") UUID organizationId,
                                                                             @Param("rangeStart") Instant rangeStart,
                                                                             @Param("rangeEnd") Instant rangeEnd);

    @Query("SELECT b.startTime AS startTime, b.priceCentsSnapshot AS priceCents " +
           "FROM BookingEntity b WHERE b.organizationId = :organizationId " +
           "AND b.professionalId = :professionalId " +
           "AND b.status = 'COMPLETED' " +
           "AND b.startTime >= :rangeStart AND b.startTime < :rangeEnd " +
           "ORDER BY b.startTime ASC")
    List<DailyCompletedAggregateProjection> findCompletedBookingsForTimelineByProfessional(@Param("organizationId") UUID organizationId,
                                                                                            @Param("professionalId") UUID professionalId,
                                                                                            @Param("rangeStart") Instant rangeStart,
                                                                                            @Param("rangeEnd") Instant rangeEnd);
}
