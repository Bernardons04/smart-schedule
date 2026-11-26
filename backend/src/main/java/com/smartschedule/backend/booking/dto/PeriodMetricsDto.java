package com.smartschedule.backend.booking.dto;

import java.time.Instant;
import java.util.List;

public record PeriodMetricsDto(
    String key,
    Instant startInclusive,
    Instant endExclusive,
    long totalRevenueCents,
    long completedCount,
    long totalBookings,
    double noShowRate,
    double cancellationRate,
    long averageTicketCents,
    List<DailyTimelineDto> dailyTimeline,
    List<TopServiceMetricsDto> topServices,
    List<StatusDistributionDto> statusDistribution
) {}
