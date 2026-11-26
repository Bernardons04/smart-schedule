package com.smartschedule.backend.booking.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record CreateBookingRequest(
    @NotNull(message = "professionalId is required")
    UUID professionalId,

    @NotNull(message = "serviceId is required")
    UUID serviceId,

    @NotNull(message = "startTime is required")
    Instant startTime,

    String customerPhone
) {}
