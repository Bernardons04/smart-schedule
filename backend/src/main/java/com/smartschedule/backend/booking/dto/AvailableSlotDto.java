package com.smartschedule.backend.booking.dto;

import java.time.OffsetDateTime;

public record AvailableSlotDto(
    OffsetDateTime startTime,
    OffsetDateTime endTime
) {}
