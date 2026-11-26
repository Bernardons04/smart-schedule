package com.smartschedule.backend.booking.dto;

import java.util.UUID;

public record OperationalMetricsDto(
    long pendingCompletionCount
) {}
