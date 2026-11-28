package com.smartschedule.backend.organization.dto;

import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import java.time.Instant;
import java.util.UUID;

public record OrganizationResponse(
    UUID id,
    String name,
    String slug,
    String logoUrl,
    String coverUrl,
    String addressText,
    String contactPhone,
    int cancellationNoticeHours,
    String primaryColor,
    String themeMode,
    MemberRole role,
    Instant createdAt,
    Instant updatedAt
) {
    public static OrganizationResponse fromEntity(OrganizationEntity entity, MemberRole role) {
        return new OrganizationResponse(
            entity.getId(),
            entity.getName(),
            entity.getSlug(),
            entity.getLogoUrl(),
            entity.getCoverUrl(),
            entity.getAddressText(),
            entity.getContactPhone(),
            entity.getCancellationNoticeHours(),
            entity.getPrimaryColor() != null ? entity.getPrimaryColor() : "#0F5257",
            entity.getThemeMode() != null ? entity.getThemeMode() : "dark",
            role,
            entity.getCreatedAt(),
            entity.getUpdatedAt()
        );
    }
}
