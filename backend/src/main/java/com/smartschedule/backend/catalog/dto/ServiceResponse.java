package com.smartschedule.backend.catalog.dto;

import java.time.Instant;
import java.util.UUID;

public record ServiceResponse(
    UUID id,
    UUID organizationId,
    String name,
    String description,
    String imageUrl,
    Integer priceCents,
    String currency,
    Integer durationMinutes,
    Boolean isActive,
    Instant createdAt,
    Instant updatedAt
) {}
