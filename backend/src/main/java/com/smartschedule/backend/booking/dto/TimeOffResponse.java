package com.smartschedule.backend.booking.dto;

import java.time.Instant;
import java.util.UUID;

public record TimeOffResponse(
    UUID id,
    UUID organizationId,
    UUID professionalId,
    Instant startDateTime,
    Instant endDateTime,
    String reason,
    Instant createdAt
) {}
