package com.smartschedule.backend.organization.dto;

import java.util.UUID;

public record PublicServiceDto(
    UUID id,
    String name,
    String description,
    String imageUrl,
    Integer priceCents,
    String currency,
    Integer durationMinutes
) {}
