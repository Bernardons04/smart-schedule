package com.smartschedule.backend.booking.controller;

import com.smartschedule.backend.booking.dto.CustomerBookingResponse;
import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.service.BookingService;
import com.smartschedule.backend.common.security.AuthUtils;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/bookings")
public class CustomerBookingController {

    private final BookingService bookingService;

    public CustomerBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping
    public ResponseEntity<List<CustomerBookingResponse>> getMyBookings(Authentication authentication) {
        UUID authId = AuthUtils.getAuthId(authentication);
        return ResponseEntity.ok(bookingService.getCustomerBookings(authId));
    }

    @PostMapping("/{bookingId}/cancel")
    public ResponseEntity<BookingResponse> cancelMyBooking(
        Authentication authentication,
        @PathVariable UUID bookingId
    ) {
        UUID authId = AuthUtils.getAuthId(authentication);
        BookingResponse response = bookingService.cancelByCustomer(authId, bookingId);
        return ResponseEntity.ok(response);
    }
}
