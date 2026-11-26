package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.UpdateWorkingHoursRequest;
import com.smartschedule.backend.catalog.dto.WorkingHourResponse;
import java.util.UUID;

public interface WorkingHoursService {

    WorkingHourResponse getWorkingHours(UUID authId, UUID organizationId, UUID professionalId);

    WorkingHourResponse updateWorkingHours(UUID authId, UUID organizationId, UUID professionalId, UpdateWorkingHoursRequest request);
}
