package com.smartschedule.backend.organization.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateOrganizationRequest(
    @Size(max = 255, message = "Name must not exceed 255 characters")
    String name,

    @Size(max = 500, message = "Logo URL must not exceed 500 characters")
    String logoUrl,

    @Size(max = 500, message = "Cover URL must not exceed 500 characters")
    String coverUrl,

    @Size(max = 500, message = "Address text must not exceed 500 characters")
    String addressText,

    @Size(max = 20, message = "Contact phone must not exceed 20 characters")
    String contactPhone,

    Integer cancellationNoticeHours,

    @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Primary color must be a valid 6-digit hex color (e.g. #0F5257)")
    String primaryColor,

    @Pattern(regexp = "^(light|dark)$", message = "Theme mode must be 'light' or 'dark'")
    String themeMode
) {}
