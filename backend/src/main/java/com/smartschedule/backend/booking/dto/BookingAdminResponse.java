package com.smartschedule.backend.booking.dto;

import com.smartschedule.backend.booking.entity.BookingStatus;
import java.time.Instant;
import java.util.UUID;

public record BookingAdminResponse(
    UUID id,
    UUID organizationId,
    UUID professionalId,
    String professionalName,
    UUID serviceId,
    String serviceName,
    int priceCents,
    int durationMinutes,
    UUID customerUserId,
    String customerName,
    String customerEmail,
    String customerPhone,
    Instant startTime,
    Instant endTime,
    BookingStatus status,
    Instant canceledAt,
    UUID canceledByUserId,
    boolean pendingCompletion,
    Instant createdAt
) {}
