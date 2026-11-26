package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.AvailabilityResponse;
import java.time.LocalDate;
import java.util.UUID;

public interface AvailabilityService {

    AvailabilityResponse getAvailability(UUID organizationId, UUID professionalId, UUID serviceId, LocalDate date);
}
