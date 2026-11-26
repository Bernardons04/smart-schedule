package com.smartschedule.backend.catalog.controller;

import com.smartschedule.backend.catalog.dto.UpdateWorkingHoursRequest;
import com.smartschedule.backend.catalog.dto.WorkingHourResponse;
import com.smartschedule.backend.catalog.service.WorkingHoursService;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/professionals/{profId}/working-hours")
@Tag(name = "Working Hours", description = "Professional weekly working hours and schedules operations")
@SecurityRequirement(name = "bearerAuth")
public class WorkingHoursController {

    private final WorkingHoursService workingHoursService;

    public WorkingHoursController(WorkingHoursService workingHoursService) {
        this.workingHoursService = workingHoursService;
    }

    @GetMapping
    @Operation(summary = "Get professional working hours", description = "Retrieves the weekly working hours schedule of a professional")
    public ResponseEntity<WorkingHourResponse> getWorkingHours(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("profId") UUID profId
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        WorkingHourResponse response = workingHoursService.getWorkingHours(user.getAuthId(), orgId, profId);
        return ResponseEntity.ok(response);
    }

    @PutMapping
    @Operation(summary = "Replace professional working hours schedule", description = "Atomically replaces the weekly schedule of a professional under pessimistic write lock")
    public ResponseEntity<WorkingHourResponse> updateWorkingHours(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("profId") UUID profId,
            @Valid @RequestBody UpdateWorkingHoursRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        WorkingHourResponse response = workingHoursService.updateWorkingHours(user.getAuthId(), orgId, profId, request);
        return ResponseEntity.ok(response);
    }
}
