package com.smartschedule.backend.booking.dto;

import java.util.UUID;

public record TopServiceMetricsDto(
    UUID serviceId,
    String serviceName,
    long completedCount,
    long revenueCents
) {}
