package com.smartschedule.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.booking.dto.BookingAdminResponse;
import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.CustomerBookingResponse;
import com.smartschedule.backend.booking.dto.UpdateBookingStatusRequest;
import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
import com.smartschedule.backend.booking.dto.TimeOffResponse;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.exception.BookingConflictException;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceId;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private ProfessionalRepository professionalRepository;

    @Mock
    private MembershipRepository membershipRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private ProfessionalServiceRepository professionalServiceRepository;

    @Mock
    private WorkingHourRepository workingHourRepository;

    @Mock
    private TimeOffRepository timeOffRepository;

    @Mock
    private MembershipGuard membershipGuard;

    private Clock clock;
    private BookingServiceImpl bookingService;

    private UUID authId;
    private UUID orgId;
    private UUID profId;
    private UUID profUserId;
    private UUID customerId;
    private UUID serviceId;

    @BeforeEach
    void setUp() {
        authId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        profId = UUID.randomUUID();
        profUserId = UUID.randomUUID();
        customerId = UUID.randomUUID();
        serviceId = UUID.randomUUID();

        // Target day: 2026-12-07 (Monday - ISO 1)
        // Clock fixed at 07:00 BRT (10:00 UTC) on 2026-12-07
        Instant fixedInstant = LocalDate.of(2026, 12, 7).atTime(7, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        clock = Clock.fixed(fixedInstant, TimeConfig.DEFAULT_ZONE);

        bookingService = new BookingServiceImpl(
            bookingRepository,
            userRepository,
            organizationRepository,
            professionalRepository,
            membershipRepository,
            serviceRepository,
            professionalServiceRepository,
            workingHourRepository,
            timeOffRepository,
            membershipGuard,
            clock
        );
    }

    private void mockPrerequisites(String existingUserPhone, int durationMinutes) {
        UserEntity customer = new UserEntity(customerId, authId, "customer@test.com", "Customer", null, existingUserPhone, Instant.now(), Instant.now());
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));

        OrganizationEntity org = new OrganizationEntity(orgId, "Org", "org", null, null, null, null, 2, Instant.now(), Instant.now());
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        MembershipEntity m = new MembershipEntity(new MembershipId(orgId, profUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipRepository.findActiveMembership(orgId, profUserId)).thenReturn(Optional.of(m));

        ServiceEntity service = new ServiceEntity(serviceId, orgId, "Corte", null, null, 4500, "BRL", durationMinutes, true, Instant.now(), Instant.now());
        when(serviceRepository.findByIdAndOrganizationId(serviceId, orgId)).thenReturn(Optional.of(service));

        when(professionalServiceRepository.existsById(new ProfessionalServiceId(profId, serviceId))).thenReturn(true);
    }

    @Test
    @DisplayName("Successfully creates booking with immutable snapshots and preserves existing phone")
    void createsBookingSuccessfully() {
        mockPrerequisites("+5511999999999", 30);

        // Monday shift: 09:00 - 12:00
        WorkingHourEntity shift = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(12, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(shift));

        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any())).thenReturn(List.of());
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any())).thenReturn(List.of());

        Instant startTime = LocalDate.of(2026, 12, 7).atTime(9, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, startTime, "+5511888888888");

        BookingResponse response = bookingService.createBooking(authId, orgId, req);

        assertNotNull(response);
        assertEquals(orgId, response.organizationId());
        assertEquals(profId, response.professionalId());
        assertEquals(serviceId, response.serviceId());
        assertEquals(customerId, response.customerUserId());
        assertEquals(startTime, response.startTime());
        assertEquals(4500, response.priceCentsSnapshot());
        assertEquals("Corte", response.serviceNameSnapshot());
        assertEquals(30, response.durationMinutesSnapshot());
        assertEquals(BookingStatus.CONFIRMED, response.status());

        // Existing phone was preserved, updatePhoneIfNull was never called
        verify(userRepository, never()).updatePhoneIfNull(any(), any(), any());
    }

    @Test
    @DisplayName("Rejects arbitrary startTime not aligned with 30-minute interval from shift start")
    void rejectsUnalignedStartTime() {
        mockPrerequisites("+5511999999999", 30);

        // Monday shift: 09:00 - 12:00
        WorkingHourEntity shift = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(12, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(shift));

        // Start time at 09:17 (not a 30-min step)
        Instant unalignedStart = LocalDate.of(2026, 12, 7).atTime(9, 17).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, unalignedStart, null);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.createBooking(authId, orgId, req)
        );
        assertEquals("Horário de início inválido: os agendamentos devem iniciar em intervalos de 30 minutos a partir do início do turno", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects booking when duration exceeds shift boundary")
    void rejectsExceedingShiftEnd() {
        mockPrerequisites("+5511999999999", 45); // 45-minute service

        // Monday shift: 09:00 - 11:00
        WorkingHourEntity shift = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(11, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(shift));

        // Start at 10:30 -> ends at 11:15 (> 11:00)
        Instant startTime = LocalDate.of(2026, 12, 7).atTime(10, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, startTime, null);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.createBooking(authId, orgId, req)
        );
        assertEquals("Duração do serviço ultrapassa o horário de término do expediente", ex.getMessage());
    }

    @Test
    @DisplayName("Rejects booking when phone is missing for user without registered phone")
    void rejectsMissingPhoneWhenUserHasNoPhone() {
        UserEntity customer = new UserEntity(customerId, authId, "customer@test.com", "Customer", null, null, Instant.now(), Instant.now());
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));

        Instant startTime = LocalDate.of(2026, 12, 7).atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, startTime, null);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.createBooking(authId, orgId, req)
        );
        assertEquals("Telefone para contato é obrigatório", ex.getMessage());
    }

    @Test
    @DisplayName("Throws BookingConflictException when colliding with pre-existing booking under lock")
    void throwsConflictOnPreExistingBooking() {
        mockPrerequisites("+5511999999999", 30);

        WorkingHourEntity shift = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(12, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(shift));
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any())).thenReturn(List.of());

        BookingEntity conflict = new BookingEntity(UUID.randomUUID(), orgId, profId, serviceId, UUID.randomUUID(),
            Instant.now(), Instant.now(), 5000, "Corte", 30, BookingStatus.CONFIRMED, null, null, Instant.now(), Instant.now());
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any()))
            .thenReturn(List.of(conflict));

        Instant startTime = LocalDate.of(2026, 12, 7).atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, startTime, null);

        assertThrows(BookingConflictException.class, () ->
            bookingService.createBooking(authId, orgId, req)
        );
    }

    // ─── Status transition tests ────────────────────────────────────────────────

    private BookingEntity makeBooking(UUID customerId, BookingStatus status, Instant start, Instant end) {
        return new BookingEntity(UUID.randomUUID(), orgId, profId, serviceId, customerId,
            start, end, 4500, "Corte", 30, status, null, null, Instant.now(), Instant.now());
    }

    private void mockOwner(UUID ownerAuthId) {
        UUID ownerUserId = UUID.randomUUID();
        MembershipEntity ownerMembership = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, ownerAuthId)).thenReturn(ownerMembership);
    }

    @Test
    @DisplayName("OWNER can mark CONFIRMED booking COMPLETED after endTime")
    void ownerCanCompleteBookingAfterEndTime() {
        // Clock is 2026-12-07 07:00 BRT — booking ended at 2026-12-07 06:00 BRT (past)
        Instant start = LocalDate.of(2026, 12, 7).atTime(5, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = LocalDate.of(2026, 12, 7).atTime(5, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BookingResponse resp = bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.COMPLETED));
        assertEquals(BookingStatus.COMPLETED, resp.status());
    }

    @Test
    @DisplayName("Cannot mark COMPLETED before endTime — returns 422")
    void cannotCompleteBeforeEndTime() {
        // Clock is 07:00 BRT — booking ends at 09:30 BRT (future)
        Instant start = LocalDate.of(2026, 12, 7).atTime(9, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = LocalDate.of(2026, 12, 7).atTime(9, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.COMPLETED)));
        assertEquals("Agendamento só pode ser concluído após o horário de término.", ex.getMessage());
    }

    @Test
    @DisplayName("OWNER can mark NO_SHOW after startTime")
    void ownerCanMarkNoShowAfterStartTime() {
        // Clock 07:00 BRT — booking started at 06:00 BRT (past start, but not past end)
        Instant start = LocalDate.of(2026, 12, 7).atTime(6, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = LocalDate.of(2026, 12, 7).atTime(7, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BookingResponse resp = bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.NO_SHOW));
        assertEquals(BookingStatus.NO_SHOW, resp.status());
    }

    @Test
    @DisplayName("Cannot mark NO_SHOW before startTime — returns 422")
    void cannotMarkNoShowBeforeStartTime() {
        // Clock 07:00 BRT — booking starts at 09:00 BRT (future)
        Instant start = LocalDate.of(2026, 12, 7).atTime(9, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = LocalDate.of(2026, 12, 7).atTime(9, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.NO_SHOW)));
        assertEquals("Ausência só pode ser registrada após o horário de início.", ex.getMessage());
    }

    @Test
    @DisplayName("Cannot change a terminal COMPLETED booking — returns 422")
    void cannotAlterTerminalCompletedBooking() {
        Instant start = LocalDate.of(2026, 12, 7).atTime(5, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.COMPLETED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.NO_SHOW)));
        assertEquals("Agendamento em estado terminal não pode ser alterado.", ex.getMessage());
    }

    @Test
    @DisplayName("Cannot change a terminal CANCELED booking — returns 422")
    void cannotAlterTerminalCanceledBooking() {
        Instant start = LocalDate.of(2026, 12, 7).atTime(9, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.CANCELED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        mockOwner(ownerAuthId);
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.updateStatus(ownerAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.COMPLETED)));
        assertEquals("Agendamento em estado terminal não pode ser alterado.", ex.getMessage());
    }

    @Test
    @DisplayName("COLLABORATOR managing another professional's booking is rejected with 404")
    void collaboratorCannotAlterAnotherProfessionalsBooking() {
        UUID otherProfId = UUID.randomUUID();  // booking belongs to a different professional
        Instant start = LocalDate.of(2026, 12, 7).atTime(5, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        // Booking's professionalId = profId, caller's professional profile is otherProfId
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID collabAuthId = UUID.randomUUID();
        UUID collabUserId = UUID.randomUUID();
        UserEntity collabUser = new UserEntity(collabUserId, collabAuthId, "collab@test.com", "Collab", null, null, Instant.now(), Instant.now());
        MembershipEntity collabMembership = new MembershipEntity(new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, collabAuthId)).thenReturn(collabMembership);
        when(userRepository.findById(collabUserId)).thenReturn(Optional.of(collabUser));
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));
        // Collaborator's professional profile is different from booking's professionalId
        ProfessionalEntity otherProf = new ProfessionalEntity(otherProfId, orgId, collabUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByOrganizationIdAndUserId(orgId, collabUserId)).thenReturn(Optional.of(otherProf));

        assertThrows(ResourceNotFoundException.class, () ->
            bookingService.updateStatus(collabAuthId, orgId, booking.getId(), new UpdateBookingStatusRequest(BookingStatus.COMPLETED)));
    }

    // ─── Cancellation tests ─────────────────────────────────────────────────────

    @Test
    @DisplayName("OWNER can cancel any booking at any time (staff cancellation)")
    void ownerCanCancelBookingAtAnyTime() {
        // Clock 07:00 BRT — booking is at 07:30 BRT (30 min from now, well inside notice window)
        Instant start = LocalDate.of(2026, 12, 7).atTime(7, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UUID ownerAuthId = UUID.randomUUID();
        UUID ownerUserId = UUID.randomUUID();
        UserEntity ownerUser = new UserEntity(ownerUserId, ownerAuthId, "owner@test.com", "Owner", null, null, Instant.now(), Instant.now());
        MembershipEntity ownerMembership = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, ownerAuthId)).thenReturn(ownerMembership);
        when(userRepository.findByAuthId(ownerAuthId)).thenReturn(Optional.of(ownerUser));
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BookingResponse resp = bookingService.cancelByStaff(ownerAuthId, orgId, booking.getId());
        assertEquals(BookingStatus.CANCELED, resp.status());
    }

    @Test
    @DisplayName("Customer can cancel at the exact deadline (inclusive)")
    void customerCanCancelAtExactDeadline() {
        // Clock 07:00 BRT — 2h notice means deadline = startTime - 2h
        // booking starts at 09:00 BRT — deadline = 07:00 BRT = clock.now() exactly → allowed
        Instant start = LocalDate.of(2026, 12, 7).atTime(9, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UserEntity customer = new UserEntity(customerId, authId, "cust@test.com", "Cust", null, "+5511999999999", Instant.now(), Instant.now());
        OrganizationEntity org = new OrganizationEntity(orgId, "Org", "org-slug", null, null, null, null, 2, Instant.now(), Instant.now());
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));
        when(bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customerId)).thenReturn(List.of(booking));
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(bookingRepository.findByIdAndOrganizationIdForUpdate(booking.getId(), orgId)).thenReturn(Optional.of(booking));

        BookingResponse resp = bookingService.cancelByCustomer(authId, booking.getId());
        assertEquals(BookingStatus.CANCELED, resp.status());
    }

    @Test
    @DisplayName("Customer cancellation is rejected after deadline — returns 422")
    void customerCannotCancelAfterDeadline() {
        // Clock 07:00 BRT — booking at 08:30 BRT: deadline = 06:30 BRT (already past) → rejected
        Instant start = LocalDate.of(2026, 12, 7).atTime(8, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UserEntity customer = new UserEntity(customerId, authId, "cust@test.com", "Cust", null, "+5511999999999", Instant.now(), Instant.now());
        OrganizationEntity org = new OrganizationEntity(orgId, "Org", "org-slug", null, null, null, null, 2, Instant.now(), Instant.now());
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));
        when(bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customerId)).thenReturn(List.of(booking));
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            bookingService.cancelByCustomer(authId, booking.getId()));
        assertEquals("O prazo limite para cancelamento deste agendamento expirou.", ex.getMessage());
    }

    @Test
    @DisplayName("Customer cannot cancel another customer's booking — returns 404")
    void customerCannotCancelAnotherCustomersBooking() {
        UserEntity customer = new UserEntity(customerId, authId, "cust@test.com", "Cust", null, "+5511999999999", Instant.now(), Instant.now());
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));
        when(bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customerId)).thenReturn(List.of()); // no booking for this customer

        assertThrows(ResourceNotFoundException.class, () ->
            bookingService.cancelByCustomer(authId, UUID.randomUUID()));
    }

    @Test
    @DisplayName("canCancel flag is consistent with deadline rule (true when at deadline)")
    void canCancelFlagIsConsistentWithDeadlineRule() {
        // Clock 07:00 BRT — booking at 09:00 BRT: deadline = 07:00 BRT = now → canCancel = true
        Instant start = LocalDate.of(2026, 12, 7).atTime(9, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(1800);
        BookingEntity booking = makeBooking(customerId, BookingStatus.CONFIRMED, start, end);

        UserEntity customer = new UserEntity(customerId, authId, "cust@test.com", "Cust", null, "+5511999999999", Instant.now(), Instant.now());
        OrganizationEntity org = new OrganizationEntity(orgId, "Org", "org-slug", null, null, null, null, 2, Instant.now(), Instant.now());
        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        UserEntity profUser = new UserEntity(profUserId, UUID.randomUUID(), "prof@test.com", "Prof", null, null, Instant.now(), Instant.now());

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(customer));
        when(bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customerId)).thenReturn(List.of(booking));
        when(organizationRepository.findAllById(java.util.Set.of(orgId))).thenReturn(List.of(org));
        when(professionalRepository.findAllById(java.util.Set.of(profId))).thenReturn(List.of(prof));
        when(userRepository.findById(profUserId)).thenReturn(Optional.of(profUser));

        List<CustomerBookingResponse> result = bookingService.getCustomerBookings(authId);
        assertEquals(1, result.size());
        assertEquals(true, result.get(0).canCancel());  // at deadline = allowed
    }
}
