package com.smartschedule.backend.catalog.dto;

import jakarta.validation.constraints.Size;

public record UpdateProfessionalRequest(
    @Size(max = 2000, message = "Bio must not exceed 2000 characters")
    String bio,

    Boolean isActive
) {}
