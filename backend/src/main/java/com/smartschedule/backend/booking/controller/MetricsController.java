package com.smartschedule.backend.booking.controller;

import com.smartschedule.backend.booking.dto.OrganizationMetricsResponse;
import com.smartschedule.backend.booking.service.MetricsService;
import com.smartschedule.backend.common.security.AuthUtils;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/metrics")
public class MetricsController {

    private final MetricsService metricsService;

    public MetricsController(MetricsService metricsService) {
        this.metricsService = metricsService;
    }

    @GetMapping
    public ResponseEntity<OrganizationMetricsResponse> getMetrics(
        Authentication authentication,
        @PathVariable UUID orgId,
        @RequestParam(defaultValue = "30d") String period,
        @RequestParam(required = false) UUID professionalId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        OrganizationMetricsResponse response = metricsService.getOrganizationMetrics(
            authId, orgId, period, professionalId
        );
        return ResponseEntity.ok(response);
    }
}
