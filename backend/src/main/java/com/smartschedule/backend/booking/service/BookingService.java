package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.BookingAdminResponse;
import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.CustomerBookingResponse;
import com.smartschedule.backend.booking.dto.UpdateBookingStatusRequest;
import com.smartschedule.backend.booking.entity.BookingStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface BookingService {

    BookingResponse createBooking(UUID authId, UUID organizationId, CreateBookingRequest request);

    List<BookingAdminResponse> getOrganizationBookings(
        UUID authId,
        UUID organizationId,
        UUID professionalId,
        BookingStatus status,
        LocalDate startDate,
        LocalDate endDate
    );

    BookingResponse updateStatus(
        UUID authId,
        UUID organizationId,
        UUID bookingId,
        UpdateBookingStatusRequest request
    );

    BookingResponse cancelByStaff(
        UUID authId,
        UUID organizationId,
        UUID bookingId
    );

    List<CustomerBookingResponse> getCustomerBookings(UUID authId);

    BookingResponse cancelByCustomer(UUID authId, UUID bookingId);
}
