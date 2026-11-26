package com.smartschedule.backend.catalog.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateServiceStatusRequest(
    @NotNull(message = "isActive is required")
    Boolean isActive
) {}
