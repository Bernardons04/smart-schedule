package com.smartschedule.backend.identity.dto;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
    UUID id,
    UUID authId,
    String email,
    String name,
    String avatarUrl,
    String phone,
    Instant createdAt,
    Instant updatedAt
) {
    public static UserResponse fromEntity(com.smartschedule.backend.identity.entity.UserEntity entity) {
        return new UserResponse(
            entity.getId(),
            entity.getAuthId(),
            entity.getEmail(),
            entity.getName(),
            entity.getAvatarUrl(),
            entity.getPhone(),
            entity.getCreatedAt(),
            entity.getUpdatedAt()
        );
    }
}
