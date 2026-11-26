package com.smartschedule.backend.booking.controller;

import com.smartschedule.backend.booking.dto.AvailabilityResponse;
import com.smartschedule.backend.booking.service.AvailabilityService;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/availability")
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    public AvailabilityController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping
    public ResponseEntity<AvailabilityResponse> getAvailability(
        @PathVariable UUID orgId,
        @RequestParam UUID professionalId,
        @RequestParam UUID serviceId,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        AvailabilityResponse response = availabilityService.getAvailability(orgId, professionalId, serviceId, date);
        return ResponseEntity.ok(response);
    }
}
