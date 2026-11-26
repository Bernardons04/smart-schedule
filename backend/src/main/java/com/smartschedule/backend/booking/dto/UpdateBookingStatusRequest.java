package com.smartschedule.backend.booking.dto;

import com.smartschedule.backend.booking.entity.BookingStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateBookingStatusRequest(
    @NotNull(message = "Status is required")
    BookingStatus status
) {}
