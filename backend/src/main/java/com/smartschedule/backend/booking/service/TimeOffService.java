package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
import com.smartschedule.backend.booking.dto.TimeOffResponse;
import java.util.List;
import java.util.UUID;

public interface TimeOffService {

    TimeOffResponse createTimeOff(UUID authId, UUID organizationId, UUID professionalId, CreateTimeOffRequest request);

    List<TimeOffResponse> getTimeOffs(UUID authId, UUID organizationId, UUID professionalId);

    void deleteTimeOff(UUID authId, UUID organizationId, UUID professionalId, UUID timeOffId);
}
