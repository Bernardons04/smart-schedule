package com.smartschedule.backend.organization.controller;

import com.smartschedule.backend.common.security.AuthUtils;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import com.smartschedule.backend.identity.service.UserService;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.dto.UpdateOrganizationRequest;
import com.smartschedule.backend.organization.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import java.io.IOException;

@RestController
@RequestMapping("/api/v1/organizations")
@Tag(name = "Organizations", description = "Endpoints for multi-tenant organizations and membership management")
@SecurityRequirement(name = "bearerAuth")
public class OrganizationController {

    private final OrganizationService organizationService;
    private final UserService userService;

    public OrganizationController(OrganizationService organizationService, UserService userService) {
        this.organizationService = organizationService;
        this.userService = userService;
    }

    private void reconcileUserFromJwt(Jwt jwt) {
        if (jwt != null) {
            AuthenticatedUser auth = AuthenticatedUser.fromJwt(jwt);
            userService.reconcileUser(
                auth.getAuthId(),
                auth.getEmail(),
                auth.getName(),
                auth.getAvatarUrl()
            );
        }
    }

    @PostMapping
    @Operation(summary = "Create a new organization", description = "Creates organization, assigns creator as OWNER, and provisions professional profile")
    public ResponseEntity<OrganizationResponse> createOrganization(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication,
        @Valid @RequestBody CreateOrganizationRequest request
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        OrganizationResponse response = organizationService.createOrganization(authId, request);
        return ResponseEntity.created(URI.create("/api/v1/organizations/" + response.id())).body(response);
    }

    @GetMapping
    @Operation(summary = "List user organizations", description = "Returns all organizations where the authenticated user is an active member")
    public ResponseEntity<List<OrganizationResponse>> getUserOrganizations(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(organizationService.getUserOrganizations(authId));
    }

    @GetMapping("/{orgId}")
    @Operation(summary = "Get organization by ID", description = "Returns organization details if the user is an active member")
    public ResponseEntity<OrganizationResponse> getOrganization(
        Authentication authentication,
        @PathVariable UUID orgId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(organizationService.getOrganization(authId, orgId));
    }

    @PatchMapping("/{orgId}")
    @Operation(summary = "Update organization", description = "Updates organization details (OWNER only)")
    public ResponseEntity<OrganizationResponse> updateOrganization(
        Authentication authentication,
        @PathVariable UUID orgId,
        @Valid @RequestBody UpdateOrganizationRequest request
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(organizationService.updateOrganization(authId, orgId, request));
    }

    @GetMapping("/{orgId}/members")
    @Operation(summary = "List organization members", description = "Returns all active members in the organization (active members only)")
    public ResponseEntity<List<MemberResponse>> getOrganizationMembers(
        Authentication authentication,
        @PathVariable UUID orgId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(organizationService.getOrganizationMembers(authId, orgId));
    }

    @PostMapping("/{orgId}/members")
    @Operation(summary = "Invite/pre-register collaborator", description = "Invites collaborator by email and creates professional profile (OWNER only)")
    public ResponseEntity<MemberResponse> inviteMember(
        Authentication authentication,
        @PathVariable UUID orgId,
        @Valid @RequestBody InviteMemberRequest request
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        MemberResponse response = organizationService.inviteMember(authId, orgId, request);
        return ResponseEntity.status(201).body(response);
    }

    @DeleteMapping("/{orgId}/members/{userId}")
    @Operation(summary = "Deactivate organization member", description = "Logically deactivates member and professional profile (OWNER only)")
    public ResponseEntity<Void> deactivateMember(
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID userId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        organizationService.deactivateMember(authId, orgId, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/{orgId}/logo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload organization logo", description = "Uploads logo image to organization-assets bucket in Supabase Storage (OWNER only)")
    public ResponseEntity<OrganizationResponse> uploadOrganizationLogo(
        Authentication authentication,
        @PathVariable UUID orgId,
        @RequestParam("file") MultipartFile file
    ) throws IOException {
        UUID authId = AuthUtils.getAuthId(authentication);
        OrganizationResponse response = organizationService.uploadOrganizationLogo(
            authId,
            orgId,
            file.getBytes(),
            file.getContentType()
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping(value = "/{orgId}/cover", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload organization cover", description = "Uploads banner/cover image to organization-assets bucket in Supabase Storage (OWNER only)")
    public ResponseEntity<OrganizationResponse> uploadOrganizationCover(
        Authentication authentication,
        @PathVariable UUID orgId,
        @RequestParam("file") MultipartFile file
    ) throws IOException {
        UUID authId = AuthUtils.getAuthId(authentication);
        OrganizationResponse response = organizationService.uploadOrganizationCover(
            authId,
            orgId,
            file.getBytes(),
            file.getContentType()
        );
        return ResponseEntity.ok(response);
    }
}
