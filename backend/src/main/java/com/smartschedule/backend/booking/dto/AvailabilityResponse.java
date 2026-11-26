package com.smartschedule.backend.booking.dto;

import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(
    LocalDate date,
    String timeZone,
    List<AvailableSlotDto> slots
) {}
