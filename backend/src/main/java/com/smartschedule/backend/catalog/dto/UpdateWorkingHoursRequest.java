package com.smartschedule.backend.catalog.dto;

import jakarta.validation.Valid;
import java.util.List;

public record UpdateWorkingHoursRequest(
    @Valid
    List<WorkingHourIntervalDto> intervals
) {
    public UpdateWorkingHoursRequest {
        if (intervals == null) {
            intervals = List.of();
        }
    }
}
