package com.smartschedule.backend.booking.repository;

import com.smartschedule.backend.booking.entity.BookingStatus;

public interface StatusAggregateProjection {
    BookingStatus getStatus();
    long getCount();
    Long getSumPriceCents();
}
