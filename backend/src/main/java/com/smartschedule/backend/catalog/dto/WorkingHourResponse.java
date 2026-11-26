package com.smartschedule.backend.catalog.dto;

import java.util.List;
import java.util.UUID;

public record WorkingHourResponse(
    UUID professionalId,
    List<WorkingHourIntervalDto> intervals
) {}
