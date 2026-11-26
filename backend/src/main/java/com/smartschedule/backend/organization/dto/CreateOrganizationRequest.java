package com.smartschedule.backend.organization.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateOrganizationRequest(
    @NotBlank(message = "Organization name is required")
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

    Integer cancellationNoticeHours
) {}
