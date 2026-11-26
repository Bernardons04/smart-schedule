package com.smartschedule.backend.booking.dto;

import com.smartschedule.backend.booking.entity.BookingStatus;
import java.time.Instant;
import java.util.UUID;

public record BookingResponse(
    UUID id,
    UUID organizationId,
    UUID professionalId,
    UUID serviceId,
    UUID customerUserId,
    Instant startTime,
    Instant endTime,
    int priceCentsSnapshot,
    String serviceNameSnapshot,
    int durationMinutesSnapshot,
    BookingStatus status,
    Instant createdAt
) {}
