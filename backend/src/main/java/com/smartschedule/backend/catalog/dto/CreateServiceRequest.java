package com.smartschedule.backend.catalog.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CreateServiceRequest(
    @NotBlank(message = "Service name is required")
    @Size(max = 255, message = "Service name must not exceed 255 characters")
    String name,

    String description,

    @NotNull(message = "Price in cents is required")
    @PositiveOrZero(message = "Price must be non-negative")
    Integer priceCents,

    @Pattern(regexp = "^BRL$", message = "Currency must be BRL")
    String currency,

    @NotNull(message = "Duration in minutes is required")
    @Positive(message = "Duration must be greater than zero")
    Integer durationMinutes
) {
    public CreateServiceRequest {
        if (currency == null) {
            currency = "BRL";
        }
    }

    @AssertTrue(message = "Duration must be a multiple of 5 minutes")
    public boolean isDurationMultipleOfFive() {
        return durationMinutes != null && durationMinutes > 0 && durationMinutes % 5 == 0;
    }
}
