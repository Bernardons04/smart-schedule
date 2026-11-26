package com.smartschedule.backend.identity.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
    @Size(min = 2, max = 255, message = "Name must be between 2 and 255 characters")
    String name,

    @Pattern(
        regexp = "^\\+[1-9]\\d{1,14}$",
        message = "Phone must be in E.164 format (e.g. +5511999998888)"
    )
    String phone
) {}
