package com.smartschedule.backend.booking.repository;

import java.time.Instant;

public interface DailyCompletedAggregateProjection {
    Instant getStartTime();
    int getPriceCents();
}
