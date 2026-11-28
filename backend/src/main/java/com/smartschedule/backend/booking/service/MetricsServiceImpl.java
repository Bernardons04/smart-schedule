package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.DailyTimelineDto;
import com.smartschedule.backend.booking.dto.OperationalMetricsDto;
import com.smartschedule.backend.booking.dto.OrganizationMetricsResponse;
import com.smartschedule.backend.booking.dto.PeriodMetricsDto;
import com.smartschedule.backend.booking.dto.StatusDistributionDto;
import com.smartschedule.backend.booking.dto.TopServiceMetricsDto;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.DailyCompletedAggregateProjection;
import com.smartschedule.backend.booking.repository.StatusAggregateProjection;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MetricsServiceImpl implements MetricsService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipGuard membershipGuard;
    private final Clock clock;

    public MetricsServiceImpl(
        BookingRepository bookingRepository,
        UserRepository userRepository,
        ProfessionalRepository professionalRepository,
        MembershipGuard membershipGuard,
        Clock clock
    ) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.professionalRepository = professionalRepository;
        this.membershipGuard = membershipGuard;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationMetricsResponse getOrganizationMetrics(
        UUID authId,
        UUID organizationId,
        String period,
        UUID requestedProfessionalId
    ) {
        Instant now = clock.instant();
        MembershipEntity caller = membershipGuard.requireActiveMember(organizationId, authId);

        UserEntity callerUser = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        UUID effectiveProfessionalId;
        boolean callerIsOwner = caller.getRole() == MemberRole.OWNER;

        if (callerIsOwner) {
            if (requestedProfessionalId != null) {
                // Validate that requested professional belongs to this organization
                professionalRepository.findByIdAndOrganizationId(requestedProfessionalId, organizationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));
                effectiveProfessionalId = requestedProfessionalId;
            } else {
                effectiveProfessionalId = null; // all professionals in org
            }
        } else {
            // COLLABORATOR: strictly restricted to their own professional profile
            ProfessionalEntity ownProf = professionalRepository.findByOrganizationIdAndUserId(organizationId, callerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

            // Force effective professional ID regardless of what was requested
            effectiveProfessionalId = ownProf.getId();
        }

        // 1. Live Operational Gauge: pending completion count (independent of period)
        long pendingCompletionCount = effectiveProfessionalId != null
            ? bookingRepository.countPendingCompletionBookingsByProfessional(organizationId, effectiveProfessionalId, now)
            : bookingRepository.countPendingCompletionBookings(organizationId, now);
        OperationalMetricsDto operationalDto = new OperationalMetricsDto(pendingCompletionCount);

        // 2. Compute half-open temporal range [T_start, T_end) in America/Sao_Paulo
        String normalizedPeriod = period != null ? period.trim().toLowerCase() : "30d";
        ZonedDateTime nowZoned = now.atZone(TimeConfig.DEFAULT_ZONE);
        LocalDate today = nowZoned.toLocalDate();

        LocalDate startDateInclusive;
        LocalDate endDateExclusive;

        switch (normalizedPeriod) {
            case "7d" -> {
                startDateInclusive = today.minusDays(6);
                endDateExclusive = today.plusDays(1);
            }
            case "30d" -> {
                startDateInclusive = today.minusDays(29);
                endDateExclusive = today.plusDays(1);
            }
            case "month" -> {
                startDateInclusive = today.withDayOfMonth(1);
                endDateExclusive = today.plusMonths(1).withDayOfMonth(1);
            }
            default -> throw new BusinessRuleException(
                "Período inválido. Valores aceitos: 7d, 30d, month"
            );
        }

        Instant startInclusiveInstant = startDateInclusive.atStartOfDay(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant endExclusiveInstant = endDateExclusive.atStartOfDay(TimeConfig.DEFAULT_ZONE).toInstant();

        // 3. Status aggregate metrics
        List<StatusAggregateProjection> statusAggregates = effectiveProfessionalId != null
            ? bookingRepository.aggregateStatusMetricsByProfessional(organizationId, effectiveProfessionalId, startInclusiveInstant, endExclusiveInstant)
            : bookingRepository.aggregateStatusMetrics(organizationId, startInclusiveInstant, endExclusiveInstant);

        Map<BookingStatus, Long> statusCounts = new EnumMap<>(BookingStatus.class);
        for (BookingStatus st : BookingStatus.values()) {
            statusCounts.put(st, 0L);
        }

        long totalRevenueCents = 0L;
        long totalBookings = 0L;

        for (StatusAggregateProjection proj : statusAggregates) {
            statusCounts.put(proj.getStatus(), proj.getCount());
            totalBookings += proj.getCount();
            if (proj.getStatus() == BookingStatus.COMPLETED) {
                totalRevenueCents = proj.getSumPriceCents() != null ? proj.getSumPriceCents() : 0L;
            }
        }

        long completedCount = statusCounts.get(BookingStatus.COMPLETED);
        long noShowCount = statusCounts.get(BookingStatus.NO_SHOW);
        long canceledCount = statusCounts.get(BookingStatus.CANCELED);

        // Rates calculation
        // noShowRate = NO_SHOW / (COMPLETED + NO_SHOW) * 100
        double noShowRate = 0.0;
        long noShowDenominator = completedCount + noShowCount;
        if (noShowDenominator > 0) {
            noShowRate = roundToOneDecimal(((double) noShowCount / noShowDenominator) * 100.0);
        }

        // cancellationRate = CANCELED / (COMPLETED + NO_SHOW + CANCELED) * 100
        double cancellationRate = 0.0;
        long resolvedDenominator = completedCount + noShowCount + canceledCount;
        if (resolvedDenominator > 0) {
            cancellationRate = roundToOneDecimal(((double) canceledCount / resolvedDenominator) * 100.0);
        }

        long averageTicketCents = completedCount > 0 ? totalRevenueCents / completedCount : 0L;

        // 4. Status distribution list
        List<StatusDistributionDto> statusDistribution = new ArrayList<>();
        for (BookingStatus st : BookingStatus.values()) {
            long count = statusCounts.get(st);
            double percentage = totalBookings > 0 ? roundToOneDecimal(((double) count / totalBookings) * 100.0) : 0.0;
            statusDistribution.add(new StatusDistributionDto(st, count, percentage));
        }

        // 5. Top Services (top 5 by volume and revenue)
        List<TopServiceMetricsDto> topServices = (effectiveProfessionalId != null
            ? bookingRepository.aggregateTopServicesByProfessional(organizationId, effectiveProfessionalId, startInclusiveInstant, endExclusiveInstant)
            : bookingRepository.aggregateTopServices(organizationId, startInclusiveInstant, endExclusiveInstant))
            .stream()
            .limit(5)
            .toList();

        // 6. Continuous Daily Timeline for [startDateInclusive, endDateExclusive)
        List<DailyCompletedAggregateProjection> completedBookings = effectiveProfessionalId != null
            ? bookingRepository.findCompletedBookingsForTimelineByProfessional(organizationId, effectiveProfessionalId, startInclusiveInstant, endExclusiveInstant)
            : bookingRepository.findCompletedBookingsForTimeline(organizationId, startInclusiveInstant, endExclusiveInstant);

        Map<LocalDate, DayAggregate> dayMap = new HashMap<>();
        for (DailyCompletedAggregateProjection b : completedBookings) {
            LocalDate dateInSp = b.getStartTime().atZone(TimeConfig.DEFAULT_ZONE).toLocalDate();
            DayAggregate agg = dayMap.computeIfAbsent(dateInSp, k -> new DayAggregate());
            agg.revenueCents += b.getPriceCents();
            agg.completedCount += 1;
        }

        List<DailyTimelineDto> dailyTimeline = new ArrayList<>();
        LocalDate currentDate = startDateInclusive;
        while (currentDate.isBefore(endDateExclusive)) {
            DayAggregate agg = dayMap.get(currentDate);
            if (agg != null) {
                dailyTimeline.add(new DailyTimelineDto(currentDate, agg.revenueCents, agg.completedCount));
            } else {
                dailyTimeline.add(new DailyTimelineDto(currentDate, 0L, 0L));
            }
            currentDate = currentDate.plusDays(1);
        }

        PeriodMetricsDto periodDto = new PeriodMetricsDto(
            normalizedPeriod,
            startInclusiveInstant,
            endExclusiveInstant,
            totalRevenueCents,
            completedCount,
            totalBookings,
            noShowRate,
            cancellationRate,
            averageTicketCents,
            dailyTimeline,
            topServices,
            statusDistribution
        );

        return new OrganizationMetricsResponse(operationalDto, periodDto);
    }

    private static double roundToOneDecimal(double val) {
        return Math.round(val * 10.0) / 10.0;
    }

    private static class DayAggregate {
        long revenueCents = 0;
        long completedCount = 0;
    }
}
