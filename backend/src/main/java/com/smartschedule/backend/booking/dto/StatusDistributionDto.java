package com.smartschedule.backend.booking.dto;

import com.smartschedule.backend.booking.entity.BookingStatus;

public record StatusDistributionDto(
    BookingStatus status,
    long count,
    double percentage
) {}
