package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.AvailabilityResponse;
import com.smartschedule.backend.booking.dto.AvailableSlotDto;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceId;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.organization.entity.MembershipEntity;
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
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityServiceImpl implements AvailabilityService {

    private static final Set<BookingStatus> OCCUPIED_STATUSES = Set.of(
        BookingStatus.CONFIRMED,
        BookingStatus.COMPLETED,
        BookingStatus.NO_SHOW
    );

    private final OrganizationRepository organizationRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipRepository membershipRepository;
    private final ServiceRepository serviceRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final WorkingHourRepository workingHourRepository;
    private final BookingRepository bookingRepository;
    private final TimeOffRepository timeOffRepository;
    private final Clock clock;

    public AvailabilityServiceImpl(
        OrganizationRepository organizationRepository,
        ProfessionalRepository professionalRepository,
        MembershipRepository membershipRepository,
        ServiceRepository serviceRepository,
        ProfessionalServiceRepository professionalServiceRepository,
        WorkingHourRepository workingHourRepository,
        BookingRepository bookingRepository,
        TimeOffRepository timeOffRepository,
        Clock clock
    ) {
        this.organizationRepository = organizationRepository;
        this.professionalRepository = professionalRepository;
        this.membershipRepository = membershipRepository;
        this.serviceRepository = serviceRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.workingHourRepository = workingHourRepository;
        this.bookingRepository = bookingRepository;
        this.timeOffRepository = timeOffRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public AvailabilityResponse getAvailability(UUID organizationId, UUID professionalId, UUID serviceId, LocalDate date) {
        ZoneId zone = TimeConfig.DEFAULT_ZONE;

        // 1. Validate Organization exists
        OrganizationEntity org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // 2. Validate Professional exists, belongs to organization, and is active
        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationId(professionalId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (!prof.isActive()) {
            throw new BusinessRuleException("Professional is not active");
        }

        // 3. Validate Membership exists and is active
        MembershipEntity membership = membershipRepository.findActiveMembership(organizationId, prof.getUserId())
            .orElseThrow(() -> new BusinessRuleException("Professional's membership is not active in this organization"));

        // 4. Validate Service exists, belongs to organization, and is active
        ServiceEntity service = serviceRepository.findByIdAndOrganizationId(serviceId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        if (!Boolean.TRUE.equals(service.getIsActive())) {
            throw new BusinessRuleException("Service is not active");
        }

        // 5. Validate Professional is associated with Service
        boolean isAssociated = professionalServiceRepository.existsById(
            new ProfessionalServiceId(professionalId, serviceId)
        );
        if (!isAssociated) {
            throw new BusinessRuleException("Professional does not offer this service");
        }

        int durationMinutes = service.getDurationMinutes();

        // 6. Calculate day bounds in America/Sao_Paulo
        ZonedDateTime startOfDayZoned = date.atStartOfDay(zone);
        ZonedDateTime endOfDayZoned = date.plusDays(1).atStartOfDay(zone);

        Instant startOfDay = startOfDayZoned.toInstant();
        Instant endOfDay = endOfDayZoned.toInstant();
        Instant now = clock.instant();

        // If the entire day is in the past, return empty slots
        if (!endOfDay.isAfter(now)) {
            return new AvailabilityResponse(date, zone.getId(), List.of());
        }

        // 7. Fetch working hours for the specific day of week (ISO 1=Monday ... 7=Sunday)
        int dayOfWeekIso = date.getDayOfWeek().getValue();
        List<WorkingHourEntity> workingHours = workingHourRepository
            .findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(professionalId)
            .stream()
            .filter(w -> w.getDayOfWeek() == dayOfWeekIso)
            .toList();

        if (workingHours.isEmpty()) {
            return new AvailabilityResponse(date, zone.getId(), List.of());
        }

        // 8. Fetch active bookings intersecting the day
        List<BookingEntity> occupiedBookings = bookingRepository.findOccupiedBookingsIntersecting(
            organizationId, professionalId, OCCUPIED_STATUSES, startOfDay, endOfDay
        );

        // 9. Fetch time_off intersecting the day
        List<TimeOffEntity> timeOffs = timeOffRepository.findConflictingTimeOffs(
            organizationId, professionalId, startOfDay, endOfDay
        );

        // 10. Generate candidate slots on 30-minute steps
        List<AvailableSlotDto> availableSlots = new ArrayList<>();

        for (WorkingHourEntity shift : workingHours) {
            LocalTime shiftStart = shift.getStartTime();
            LocalTime shiftEnd = shift.getEndTime();

            LocalTime candidateStart = shiftStart;

            // Generate candidates: candidateStart + durationMinutes <= shiftEnd
            while (true) {
                LocalTime candidateEnd = candidateStart.plusMinutes(durationMinutes);

                // Stop if end time overflows past midnight or exceeds shift end
                if (candidateEnd.isBefore(candidateStart) || candidateEnd.isAfter(shiftEnd)) {
                    break;
                }

                ZonedDateTime slotStartZoned = date.atTime(candidateStart).atZone(zone);
                ZonedDateTime slotEndZoned = date.atTime(candidateEnd).atZone(zone);

                Instant slotStartInstant = slotStartZoned.toInstant();
                Instant slotEndInstant = slotEndZoned.toInstant();

                // Candidate must be in the future (strictly > now)
                if (slotStartInstant.isAfter(now)) {
                    // Check intersection with occupied bookings: [start, end)
                    boolean conflictsWithBooking = occupiedBookings.stream().anyMatch(b ->
                        b.getStartTime().isBefore(slotEndInstant) && b.getEndTime().isAfter(slotStartInstant)
                    );

                    // Check intersection with time_off: [start, end)
                    boolean conflictsWithTimeOff = timeOffs.stream().anyMatch(t ->
                        t.getStartDateTime().isBefore(slotEndInstant) && t.getEndDateTime().isAfter(slotStartInstant)
                    );

                    if (!conflictsWithBooking && !conflictsWithTimeOff) {
                        availableSlots.add(new AvailableSlotDto(
                            slotStartZoned.toOffsetDateTime(),
                            slotEndZoned.toOffsetDateTime()
                        ));
                    }
                }

                // Advance by fixed 30-minute step
                LocalTime nextStart = candidateStart.plusMinutes(30);
                if (nextStart.isBefore(candidateStart) || !nextStart.isBefore(shiftEnd)) {
                    break;
                }
                candidateStart = nextStart;
            }
        }

        // Sort by start time ascending
        availableSlots.sort(Comparator.comparing(AvailableSlotDto::startTime));

        return new AvailabilityResponse(date, zone.getId(), availableSlots);
    }
}
