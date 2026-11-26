package com.smartschedule.backend.organization.dto;

import com.smartschedule.backend.organization.entity.MemberRole;
import java.time.Instant;
import java.util.UUID;

public record MemberResponse(
    UUID organizationId,
    UUID userId,
    String email,
    String name,
    String avatarUrl,
    MemberRole role,
    boolean isActive,
    Instant createdAt
) {}
