package com.smartschedule.backend.booking.dto;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;

public record CreateTimeOffRequest(
    @NotNull(message = "startDateTime is required")
    Instant startDateTime,

    @NotNull(message = "endDateTime is required")
    Instant endDateTime,

    String reason
) {}
