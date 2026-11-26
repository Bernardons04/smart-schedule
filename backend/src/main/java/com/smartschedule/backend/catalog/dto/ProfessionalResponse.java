package com.smartschedule.backend.catalog.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProfessionalResponse(
    UUID id,
    UUID organizationId,
    UUID userId,
    String name,
    String email,
    String avatarUrl,
    String bio,
    Boolean isActive,
    List<UUID> serviceIds,
    Instant createdAt,
    Instant updatedAt
) {}
