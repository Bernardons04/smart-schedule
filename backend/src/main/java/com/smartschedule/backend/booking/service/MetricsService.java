package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.OrganizationMetricsResponse;
import java.util.UUID;

public interface MetricsService {

    OrganizationMetricsResponse getOrganizationMetrics(
        UUID authId,
        UUID organizationId,
        String period,
        UUID requestedProfessionalId
    );
}
