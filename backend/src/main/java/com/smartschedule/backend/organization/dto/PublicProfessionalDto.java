package com.smartschedule.backend.organization.dto;

import java.util.List;
import java.util.UUID;

public record PublicProfessionalDto(
    UUID id,
    String name,
    String avatarUrl,
    String bio,
    List<UUID> serviceIds
) {}
