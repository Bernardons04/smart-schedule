package com.smartschedule.backend.booking.repository;

import java.util.UUID;

public interface TopServiceAggregateProjection {
    UUID getServiceId();
    String getServiceName();
    long getCompletedCount();
    long getRevenueCents();
}
