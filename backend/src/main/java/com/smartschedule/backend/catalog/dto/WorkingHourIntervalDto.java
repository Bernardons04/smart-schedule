package com.smartschedule.backend.catalog.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;

public record WorkingHourIntervalDto(
    @NotNull(message = "dayOfWeek is required")
    @Min(value = 1, message = "dayOfWeek must be between 1 (Monday) and 7 (Sunday)")
    @Max(value = 7, message = "dayOfWeek must be between 1 (Monday) and 7 (Sunday)")
    Integer dayOfWeek,

    @NotNull(message = "startTime is required")
    @JsonFormat(pattern = "HH:mm")
    LocalTime startTime,

    @NotNull(message = "endTime is required")
    @JsonFormat(pattern = "HH:mm")
    LocalTime endTime
) {}
