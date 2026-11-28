package com.smartschedule.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.booking.dto.AvailabilityResponse;
import com.smartschedule.backend.booking.dto.AvailableSlotDto;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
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
import java.time.OffsetDateTime;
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
class AvailabilityServiceTest {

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
    private BookingRepository bookingRepository;

    @Mock
    private TimeOffRepository timeOffRepository;

    private Clock clock;
    private AvailabilityServiceImpl availabilityService;

    private UUID orgId;
    private UUID profId;
    private UUID userId;
    private UUID serviceId;
    private LocalDate targetDate; // 2026-12-07 is a Monday (ISO 1)

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        profId = UUID.randomUUID();
        userId = UUID.randomUUID();
        serviceId = UUID.randomUUID();

        // Fixed clock at 2026-12-07 07:00:00 UTC (04:00:00 BRT)
        // All daytime slots will be strictly in the future
        clock = Clock.fixed(Instant.parse("2026-12-07T07:00:00Z"), ZoneId.of("UTC"));

        availabilityService = new AvailabilityServiceImpl(
            organizationRepository,
            professionalRepository,
            membershipRepository,
            serviceRepository,
            professionalServiceRepository,
            workingHourRepository,
            bookingRepository,
            timeOffRepository,
            clock
        );

        targetDate = LocalDate.of(2026, 12, 7);
    }

    private void mockPrerequisites(boolean profActive, boolean memberActive, boolean serviceActive, boolean associated, int durationMinutes) {
        OrganizationEntity org = new OrganizationEntity(orgId, "Org", "org", null, null, null, null, 2, Instant.now(), Instant.now());
        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, userId, "Bio", profActive, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId)).thenReturn(Optional.of(prof));

        if (profActive) {
            if (memberActive) {
                MembershipEntity m = new MembershipEntity(new MembershipId(orgId, userId), MemberRole.COLLABORATOR, true, Instant.now());
                when(membershipRepository.findActiveMembership(orgId, userId)).thenReturn(Optional.of(m));
            } else {
                when(membershipRepository.findActiveMembership(orgId, userId)).thenReturn(Optional.empty());
                return;
            }

            ServiceEntity service = new ServiceEntity(serviceId, orgId, "Corte", null, null, 5000, "BRL", durationMinutes, serviceActive, Instant.now(), Instant.now());
            when(serviceRepository.findByIdAndOrganizationId(serviceId, orgId)).thenReturn(Optional.of(service));

            if (serviceActive) {
                when(professionalServiceRepository.existsById(new ProfessionalServiceId(profId, serviceId))).thenReturn(associated);
            }
        }
    }

    @Test
    @DisplayName("Throws ResourceNotFoundException when organization not found")
    void orgNotFoundThrows() {
        when(organizationRepository.findById(orgId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () ->
            availabilityService.getAvailability(orgId, profId, serviceId, targetDate)
        );
    }

    @Test
    @DisplayName("Throws BusinessRuleException when professional is inactive")
    void profInactiveThrows() {
        mockPrerequisites(false, true, true, true, 30);
        assertThrows(BusinessRuleException.class, () ->
            availabilityService.getAvailability(orgId, profId, serviceId, targetDate)
        );
    }

    @Test
    @DisplayName("Throws BusinessRuleException when service is not offered by professional")
    void notAssociatedThrows() {
        mockPrerequisites(true, true, true, false, 30);
        assertThrows(BusinessRuleException.class, () ->
            availabilityService.getAvailability(orgId, profId, serviceId, targetDate)
        );
    }

    @Test
    @DisplayName("Generates slots at 30-minute intervals respecting 30-minute duration")
    void generatesThirtyMinuteSlots() {
        mockPrerequisites(true, true, true, true, 30);

        // Shift 09:00 to 11:00 on Monday (ISO 1)
        WorkingHourEntity w1 = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(11, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(w1));
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any())).thenReturn(List.of());

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);

        // Expected slots: 09:00-09:30, 09:30-10:00, 10:00-10:30, 10:30-11:00 (4 slots)
        assertEquals(4, response.slots().size());
        assertEquals("09:00", response.slots().get(0).startTime().toLocalTime().toString());
        assertEquals("09:30", response.slots().get(0).endTime().toLocalTime().toString());
        assertEquals("10:30", response.slots().get(3).startTime().toLocalTime().toString());
        assertEquals("11:00", response.slots().get(3).endTime().toLocalTime().toString());
    }

    @Test
    @DisplayName("Generates slots at 30-minute intervals with 45-minute duration and enforces shift boundary")
    void generatesFortyFiveMinuteSlotsWithBoundary() {
        mockPrerequisites(true, true, true, true, 45);

        // Shift 09:00 to 11:00
        WorkingHourEntity w1 = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(11, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(w1));
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any())).thenReturn(List.of());

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);

        // Candidates:
        // 09:00 -> ends 09:45 (OK)
        // 09:30 -> ends 10:15 (OK)
        // 10:00 -> ends 10:45 (OK)
        // 10:30 -> ends 11:15 (> 11:00! Discarded!)
        assertEquals(3, response.slots().size());
        assertEquals("09:00", response.slots().get(0).startTime().toLocalTime().toString());
        assertEquals("09:45", response.slots().get(0).endTime().toLocalTime().toString());
        assertEquals("10:00", response.slots().get(2).startTime().toLocalTime().toString());
        assertEquals("10:45", response.slots().get(2).endTime().toLocalTime().toString());
    }

    @Test
    @DisplayName("Excludes slots that conflict with CONFIRMED bookings and time_off")
    void excludesConflictingSlots() {
        mockPrerequisites(true, true, true, true, 30);

        // Shift 08:00 to 11:00 (6 potential slots: 08:00, 08:30, 09:00, 09:30, 10:00, 10:30)
        WorkingHourEntity w1 = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(8, 0), LocalTime.of(11, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(w1));

        // Booking at 08:30 - 09:00
        ZoneId zone = TimeConfig.DEFAULT_ZONE;
        Instant bStart = targetDate.atTime(8, 30).atZone(zone).toInstant();
        Instant bEnd   = targetDate.atTime(9, 0).atZone(zone).toInstant();
        BookingEntity booking = new BookingEntity(UUID.randomUUID(), orgId, profId, serviceId, UUID.randomUUID(),
            bStart, bEnd, 5000, "Corte", 30, BookingStatus.CONFIRMED, null, null, Instant.now(), Instant.now());

        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any()))
            .thenReturn(List.of(booking));

        // TimeOff at 10:00 - 11:00
        Instant tStart = targetDate.atTime(10, 0).atZone(zone).toInstant();
        Instant tEnd   = targetDate.atTime(11, 0).atZone(zone).toInstant();
        TimeOffEntity timeOff = new TimeOffEntity(UUID.randomUUID(), orgId, profId, tStart, tEnd, "Consulta", Instant.now());

        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any()))
            .thenReturn(List.of(timeOff));

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);

        // 08:00-08:30 -> Available
        // 08:30-09:00 -> Blocked by booking
        // 09:00-09:30 -> Available
        // 09:30-10:00 -> Available
        // 10:00-10:30 -> Blocked by timeOff
        // 10:30-11:00 -> Blocked by timeOff
        assertEquals(3, response.slots().size());
        assertEquals("08:00", response.slots().get(0).startTime().toLocalTime().toString());
        assertEquals("09:00", response.slots().get(1).startTime().toLocalTime().toString());
        assertEquals("09:30", response.slots().get(2).startTime().toLocalTime().toString());
    }

    @Test
    @DisplayName("Blocks 15-minute slot when CONFIRMED booking occupies that exact time")
    void fifteenMinuteBookingBlocksExactSlot() {
        mockPrerequisites(true, true, true, true, 15);

        // Split shift: 09:00-12:00 and 13:00-18:00 (Diego-style with lunch break)
        ZoneId zone = TimeConfig.DEFAULT_ZONE;
        WorkingHourEntity morning   = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(12, 0), Instant.now());
        WorkingHourEntity afternoon = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(13, 0), LocalTime.of(18, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId))
            .thenReturn(List.of(morning, afternoon));

        // CONFIRMED 15-min booking at 14:00–14:15 BRT (within afternoon shift)
        Instant bStart = targetDate.atTime(14, 0).atZone(zone).toInstant();
        Instant bEnd   = targetDate.atTime(14, 15).atZone(zone).toInstant();
        BookingEntity booking = new BookingEntity(
            UUID.randomUUID(), orgId, profId, serviceId, UUID.randomUUID(),
            bStart, bEnd, 2500, "Acabamento", 15, BookingStatus.CONFIRMED, null, null, Instant.now(), Instant.now()
        );
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any()))
            .thenReturn(List.of(booking));
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any()))
            .thenReturn(List.of());

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);
        List<AvailableSlotDto> slots = response.slots();

        // 14:00 must be blocked; 14:30 must still be available
        boolean has1400 = slots.stream().anyMatch(s -> "14:00".equals(s.startTime().toLocalTime().toString()));
        boolean has1430 = slots.stream().anyMatch(s -> "14:30".equals(s.startTime().toLocalTime().toString()));
        assertFalse(has1400, "14:00 slot must be blocked by the CONFIRMED 15-min booking");
        assertTrue(has1430,  "14:30 slot must remain available");
        // 6 morning slots (09:00-11:30) + 9 afternoon slots (13:00–13:30, 14:30–17:30) = 15
        assertEquals(15, slots.size(), "Expected 15 available slots with 14:00 blocked");
    }

    @Test
    @DisplayName("Break period between shifts generates no slot at the boundary (12:00 with 15-min service)")
    void breakBetweenShiftsGeneratesNoSlotAtShiftBoundary() {
        mockPrerequisites(true, true, true, true, 15);

        ZoneId zone = TimeConfig.DEFAULT_ZONE;
        WorkingHourEntity morning   = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(9, 0), LocalTime.of(12, 0), Instant.now());
        WorkingHourEntity afternoon = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(13, 0), LocalTime.of(18, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId))
            .thenReturn(List.of(morning, afternoon));
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any()))
            .thenReturn(List.of());
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any()))
            .thenReturn(List.of());

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);
        List<AvailableSlotDto> slots = response.slots();

        // 12:00 must NEVER appear: candidateEnd = 12:15 > shiftEnd = 12:00 → rejected
        boolean has1200 = slots.stream().anyMatch(s -> "12:00".equals(s.startTime().toLocalTime().toString()));
        boolean has1130 = slots.stream().anyMatch(s -> "11:30".equals(s.startTime().toLocalTime().toString()));
        assertFalse(has1200, "12:00 slot must NOT be generated when shift ends exactly at 12:00");
        assertTrue(has1130,  "11:30 must be the last morning slot (ends 11:45 ≤ 12:00)");
    }

    @Test
    @DisplayName("Discards past slots based on Clock.instant()")
    void discardsPastSlots() {
        // Fix clock at 09:15 AM BRT on the target day
        Instant clockNow = targetDate.atTime(9, 15).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        clock = Clock.fixed(clockNow, TimeConfig.DEFAULT_ZONE);

        availabilityService = new AvailabilityServiceImpl(
            organizationRepository, professionalRepository, membershipRepository,
            serviceRepository, professionalServiceRepository, workingHourRepository,
            bookingRepository, timeOffRepository, clock
        );

        mockPrerequisites(true, true, true, true, 30);

        WorkingHourEntity w1 = new WorkingHourEntity(UUID.randomUUID(), profId, 1, LocalTime.of(8, 0), LocalTime.of(11, 0), Instant.now());
        when(workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(profId)).thenReturn(List.of(w1));
        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), any(), any())).thenReturn(List.of());
        when(timeOffRepository.findConflictingTimeOffs(eq(orgId), eq(profId), any(), any())).thenReturn(List.of());

        AvailabilityResponse response = availabilityService.getAvailability(orgId, profId, serviceId, targetDate);

        // Slots 08:00 and 08:30 and 09:00 are <= 09:15, so discarded!
        // First available slot must be 09:30!
        assertFalse(response.slots().isEmpty());
        assertEquals("09:30", response.slots().get(0).startTime().toLocalTime().toString());
    }
}
