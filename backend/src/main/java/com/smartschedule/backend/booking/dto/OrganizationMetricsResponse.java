package com.smartschedule.backend.booking.dto;

public record OrganizationMetricsResponse(
    OperationalMetricsDto operational,
    PeriodMetricsDto period
) {}
