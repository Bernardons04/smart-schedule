package com.smartschedule.backend.organization.dto;

import java.util.List;
import java.util.UUID;

public record PublicOrganizationResponse(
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
    List<PublicServiceDto> services,
    List<PublicProfessionalDto> professionals
) {}
