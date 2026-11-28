package com.smartschedule.backend.booking.controller;

import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
import com.smartschedule.backend.booking.dto.TimeOffResponse;
import com.smartschedule.backend.booking.service.TimeOffService;
import com.smartschedule.backend.common.security.AuthUtils;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import com.smartschedule.backend.identity.service.UserService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/professionals/{profId}/time-off")
public class TimeOffController {

    private final TimeOffService timeOffService;
    private final UserService userService;

    public TimeOffController(TimeOffService timeOffService, UserService userService) {
        this.timeOffService = timeOffService;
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
    public ResponseEntity<TimeOffResponse> createTimeOff(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID profId,
        @Valid @RequestBody CreateTimeOffRequest request
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        TimeOffResponse response = timeOffService.createTimeOff(authId, orgId, profId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<TimeOffResponse>> listTimeOffs(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID profId
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(timeOffService.getTimeOffs(authId, orgId, profId));
    }

    @DeleteMapping("/{timeOffId}")
    public ResponseEntity<Void> deleteTimeOff(
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID profId,
        @PathVariable UUID timeOffId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        timeOffService.deleteTimeOff(authId, orgId, profId, timeOffId);
        return ResponseEntity.noContent().build();
    }
}

