package com.smartschedule.backend.shared.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "Health Check", description = "Application health status and server time")
public class HealthCheckController {

    private final Clock clock;

    public HealthCheckController(Clock clock) {
        this.clock = clock;
    }

    @GetMapping
    @Operation(summary = "Check application health", description = "Returns UP status with the current UTC instant")
    public ResponseEntity<Map<String, Object>> checkHealth() {
        return ResponseEntity.ok(Map.of(
            "status", "UP",
            "timestamp", Instant.now(clock).toString(),
            "service", "smartschedule-backend"
        ));
    }
}
