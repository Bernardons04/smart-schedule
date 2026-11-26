package com.smartschedule.backend.booking.dto;

import java.time.LocalDate;

public record DailyTimelineDto(
    LocalDate date,
    long revenueCents,
    long completedCount
) {}
