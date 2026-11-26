package com.smartschedule.backend.identity.controller;

import com.smartschedule.backend.identity.config.AuthenticatedUser;
import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "User Identity", description = "Current authenticated user profile operations")
@SecurityRequirement(name = "bearerAuth")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    @Operation(summary = "Get or reconcile current user profile", description = "Reconciles the user against public.users and returns profile data")
    public ResponseEntity<UserResponse> getOrCreateCurrentUser(@AuthenticationPrincipal Jwt jwt) {
        AuthenticatedUser auth = AuthenticatedUser.fromJwt(jwt);
        UserResponse response = userService.reconcileUser(
            auth.getAuthId(),
            auth.getEmail(),
            auth.getName(),
            auth.getAvatarUrl()
        );
        return ResponseEntity.ok(response);
    }

    @PatchMapping("/me")
    @Operation(summary = "Update current user profile", description = "Updates phone in E.164 format and/or name")
    public ResponseEntity<UserResponse> updateCurrentUser(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UpdateProfileRequest request
    ) {
        AuthenticatedUser auth = AuthenticatedUser.fromJwt(jwt);
        UserResponse response = userService.updateProfile(auth.getAuthId(), request);
        return ResponseEntity.ok(response);
    }
}
