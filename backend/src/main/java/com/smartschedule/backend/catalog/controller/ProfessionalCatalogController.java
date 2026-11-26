package com.smartschedule.backend.catalog.controller;

import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.dto.SyncProfessionalServicesRequest;
import com.smartschedule.backend.catalog.dto.UpdateProfessionalRequest;
import com.smartschedule.backend.catalog.service.ProfessionalCatalogService;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/professionals")
@Tag(name = "Catalog Professionals", description = "Professionals and service associations management operations")
@SecurityRequirement(name = "bearerAuth")
public class ProfessionalCatalogController {

    private final ProfessionalCatalogService professionalCatalogService;

    public ProfessionalCatalogController(ProfessionalCatalogService professionalCatalogService) {
        this.professionalCatalogService = professionalCatalogService;
    }

    @GetMapping
    @Operation(summary = "List professionals", description = "Lists professionals belonging to the organization with their associated services")
    public ResponseEntity<List<ProfessionalResponse>> listProfessionals(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        List<ProfessionalResponse> list = professionalCatalogService.listProfessionals(user.getAuthId(), orgId);
        return ResponseEntity.ok(list);
    }

    @GetMapping("/{profId}")
    @Operation(summary = "Get professional details", description = "Retrieves professional profile and associated services")
    public ResponseEntity<ProfessionalResponse> getProfessional(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("profId") UUID profId
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ProfessionalResponse response = professionalCatalogService.getProfessional(user.getAuthId(), orgId, profId);
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{profId}")
    @Operation(summary = "Update professional profile and/or readiness status", description = "Updates bio and/or isActive (validates strict readiness triad)")
    public ResponseEntity<ProfessionalResponse> updateProfessional(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("profId") UUID profId,
            @Valid @RequestBody UpdateProfessionalRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ProfessionalResponse response = professionalCatalogService.updateProfessional(user.getAuthId(), orgId, profId, request);
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{profId}/services")
    @Operation(summary = "Synchronize professional services", description = "Synchronizes services offered by this professional under pessimistic lock ordering")
    public ResponseEntity<ProfessionalResponse> syncServices(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("profId") UUID profId,
            @RequestBody SyncProfessionalServicesRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ProfessionalResponse response = professionalCatalogService.syncServices(user.getAuthId(), orgId, profId, request);
        return ResponseEntity.ok(response);
    }
}
