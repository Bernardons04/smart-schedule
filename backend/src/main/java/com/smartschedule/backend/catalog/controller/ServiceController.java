package com.smartschedule.backend.catalog.controller;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.UpdateServiceRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import com.smartschedule.backend.catalog.service.CatalogService;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/services")
@Tag(name = "Catalog Services", description = "Services catalog management operations")
@SecurityRequirement(name = "bearerAuth")
public class ServiceController {

    private final CatalogService catalogService;

    public ServiceController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    @Operation(summary = "List services", description = "Lists services belonging to the organization")
    public ResponseEntity<List<ServiceResponse>> listServices(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @RequestParam(name = "activeOnly", required = false, defaultValue = "false") boolean activeOnly
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        List<ServiceResponse> services = catalogService.listServices(user.getAuthId(), orgId, activeOnly);
        return ResponseEntity.ok(services);
    }

    @GetMapping("/{serviceId}")
    @Operation(summary = "Get service details", description = "Retrieves details of a specific service")
    public ResponseEntity<ServiceResponse> getService(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("serviceId") UUID serviceId
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ServiceResponse service = catalogService.getService(user.getAuthId(), orgId, serviceId);
        return ResponseEntity.ok(service);
    }

    @PostMapping
    @Operation(summary = "Create service", description = "Creates a new service within the organization (OWNER only)")
    public ResponseEntity<ServiceResponse> createService(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @Valid @RequestBody CreateServiceRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ServiceResponse service = catalogService.createService(user.getAuthId(), orgId, request);
        return ResponseEntity
                .created(URI.create("/api/v1/organizations/" + orgId + "/services/" + service.id()))
                .body(service);
    }

    @PutMapping("/{serviceId}")
    @Operation(summary = "Update service", description = "Updates service details (OWNER only)")
    public ResponseEntity<ServiceResponse> updateService(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("serviceId") UUID serviceId,
            @Valid @RequestBody UpdateServiceRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ServiceResponse service = catalogService.updateService(user.getAuthId(), orgId, serviceId, request);
        return ResponseEntity.ok(service);
    }

    @DeleteMapping("/{serviceId}")
    @Operation(summary = "Deactivate service", description = "Logically deactivates a service (OWNER only)")
    public ResponseEntity<Void> deactivateService(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("serviceId") UUID serviceId
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        catalogService.deactivateService(user.getAuthId(), orgId, serviceId);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{serviceId}/status")
    @Operation(summary = "Update service status", description = "Activates or deactivates a service (OWNER only)")
    public ResponseEntity<ServiceResponse> updateServiceStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("serviceId") UUID serviceId,
            @Valid @RequestBody UpdateServiceStatusRequest request
    ) {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        ServiceResponse service = catalogService.updateServiceStatus(user.getAuthId(), orgId, serviceId, request);
        return ResponseEntity.ok(service);
    }

    @PostMapping(value = "/{serviceId}/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload service image", description = "Uploads an image for the service to Supabase Storage (OWNER only)")
    public ResponseEntity<ServiceResponse> uploadServiceImage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("orgId") UUID orgId,
            @PathVariable("serviceId") UUID serviceId,
            @RequestParam("file") MultipartFile file
    ) throws IOException {
        AuthenticatedUser user = AuthenticatedUser.fromJwt(jwt);
        byte[] bytes = file.getBytes();
        ServiceResponse service = catalogService.uploadServiceImage(
                user.getAuthId(),
                orgId,
                serviceId,
                bytes,
                file.getContentType()
        );
        return ResponseEntity.ok(service);
    }
}
