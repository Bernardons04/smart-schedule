package com.smartschedule.backend.booking.dto;

import com.smartschedule.backend.booking.entity.BookingStatus;
import java.time.Instant;
import java.util.UUID;

public record CustomerBookingResponse(
    UUID id,
    UUID organizationId,
    String organizationName,
    String organizationSlug,
    UUID professionalId,
    String professionalName,
    UUID serviceId,
    String serviceName,
    int priceCents,
    int durationMinutes,
    Instant startTime,
    Instant endTime,
    BookingStatus status,
    boolean canCancel,
    Instant createdAt
) {}
