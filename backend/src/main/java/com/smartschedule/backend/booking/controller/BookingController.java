package com.smartschedule.backend.booking.controller;

import com.smartschedule.backend.booking.dto.BookingAdminResponse;
import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.UpdateBookingStatusRequest;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.service.BookingService;
import com.smartschedule.backend.common.security.AuthUtils;
import com.smartschedule.backend.identity.config.AuthenticatedUser;
import com.smartschedule.backend.identity.service.UserService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/organizations/{orgId}/bookings")
public class BookingController {

    private final BookingService bookingService;
    private final UserService userService;

    public BookingController(BookingService bookingService, UserService userService) {
        this.bookingService = bookingService;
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
    public ResponseEntity<BookingResponse> createBooking(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication,
        @PathVariable UUID orgId,
        @Valid @RequestBody CreateBookingRequest request
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        BookingResponse response = bookingService.createBooking(authId, orgId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<BookingAdminResponse>> listBookings(
        @AuthenticationPrincipal Jwt jwt,
        Authentication authentication,
        @PathVariable UUID orgId,
        @RequestParam(required = false) UUID professionalId,
        @RequestParam(required = false) BookingStatus status,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        reconcileUserFromJwt(jwt);
        UUID authId = AuthUtils.getAuthId(authentication);
        List<BookingAdminResponse> bookings = bookingService.getOrganizationBookings(
            authId, orgId, professionalId, status, startDate, endDate);
        return ResponseEntity.ok(bookings);
    }

    @PatchMapping("/{bookingId}/status")
    public ResponseEntity<BookingResponse> updateStatus(
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID bookingId,
        @Valid @RequestBody UpdateBookingStatusRequest request
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        BookingResponse response = bookingService.updateStatus(authId, orgId, bookingId, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<BookingResponse> cancelByStaff(
        Authentication authentication,
        @PathVariable UUID orgId,
        @PathVariable UUID bookingId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        BookingResponse response = bookingService.cancelByStaff(authId, orgId, bookingId);
        return ResponseEntity.ok(response);
    }
}

