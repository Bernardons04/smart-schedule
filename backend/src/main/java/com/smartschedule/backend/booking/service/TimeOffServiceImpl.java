package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
import com.smartschedule.backend.booking.dto.TimeOffResponse;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TimeOffServiceImpl implements TimeOffService {

    private static final Set<BookingStatus> OCCUPIED_STATUSES = Set.of(
        BookingStatus.CONFIRMED,
        BookingStatus.COMPLETED,
        BookingStatus.NO_SHOW
    );

    private final TimeOffRepository timeOffRepository;
    private final BookingRepository bookingRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipGuard membershipGuard;
    private final Clock clock;

    public TimeOffServiceImpl(
        TimeOffRepository timeOffRepository,
        BookingRepository bookingRepository,
        ProfessionalRepository professionalRepository,
        MembershipGuard membershipGuard,
        Clock clock
    ) {
        this.timeOffRepository = timeOffRepository;
        this.bookingRepository = bookingRepository;
        this.professionalRepository = professionalRepository;
        this.membershipGuard = membershipGuard;
        this.clock = clock;
    }

    @Override
    @Transactional
    public TimeOffResponse createTimeOff(UUID authId, UUID organizationId, UUID professionalId, CreateTimeOffRequest request) {
        Instant now = clock.instant();

        // 1. Authorize: OWNER can manage any professional; COLLABORATOR only their own
        MembershipEntity callerMembership = membershipGuard.requireActiveMember(organizationId, authId);

        // 2. Validate start < end
        if (!request.startDateTime().isBefore(request.endDateTime())) {
            throw new BusinessRuleException("O horário de início do bloqueio deve ser anterior ao horário de término");
        }

        // 3. Acquire same pessimistic lock on the Professional (shared with createBooking)
        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationIdForUpdate(professionalId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (callerMembership.getRole() != MemberRole.OWNER && !prof.getUserId().equals(callerMembership.getUserId())) {
            throw new ResourceNotFoundException("Professional not found");
        }

        // 4. Verify no occupied bookings intersect with requested time off window
        List<BookingEntity> occupiedBookings = bookingRepository.findOccupiedBookingsIntersecting(
            organizationId, professionalId, OCCUPIED_STATUSES, request.startDateTime(), request.endDateTime()
        );

        if (!occupiedBookings.isEmpty()) {
            throw new BusinessRuleException("Não é possível bloquear o horário pois existem agendamentos ativos no período selecionado");
        }

        // 5. Persist TimeOffEntity
        TimeOffEntity timeOff = new TimeOffEntity(
            UUID.randomUUID(),
            organizationId,
            professionalId,
            request.startDateTime(),
            request.endDateTime(),
            request.reason(),
            now
        );

        timeOffRepository.saveAndFlush(timeOff);

        return new TimeOffResponse(
            timeOff.getId(),
            timeOff.getOrganizationId(),
            timeOff.getProfessionalId(),
            timeOff.getStartDateTime(),
            timeOff.getEndDateTime(),
            timeOff.getReason(),
            timeOff.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<TimeOffResponse> getTimeOffs(UUID authId, UUID organizationId, UUID professionalId) {
        MembershipEntity callerMembership = membershipGuard.requireActiveMember(organizationId, authId);

        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationId(professionalId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (callerMembership.getRole() != MemberRole.OWNER && !prof.getUserId().equals(callerMembership.getUserId())) {
            throw new ResourceNotFoundException("Professional not found");
        }

        return timeOffRepository.findAllByOrganizationIdAndProfessionalIdOrderByStartDateTimeAsc(organizationId, professionalId)
            .stream()
            .map(t -> new TimeOffResponse(
                t.getId(),
                t.getOrganizationId(),
                t.getProfessionalId(),
                t.getStartDateTime(),
                t.getEndDateTime(),
                t.getReason(),
                t.getCreatedAt()
            ))
            .toList();
    }

    @Override
    @Transactional
    public void deleteTimeOff(UUID authId, UUID organizationId, UUID professionalId, UUID timeOffId) {
        MembershipEntity callerMembership = membershipGuard.requireActiveMember(organizationId, authId);

        // Acquire pessimistic write lock on the Professional (shared with createBooking and createTimeOff)
        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationIdForUpdate(professionalId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (callerMembership.getRole() != MemberRole.OWNER && !prof.getUserId().equals(callerMembership.getUserId())) {
            throw new ResourceNotFoundException("Professional not found");
        }

        TimeOffEntity timeOff = timeOffRepository.findByIdAndOrganizationIdAndProfessionalId(timeOffId, organizationId, professionalId)
            .orElseThrow(() -> new ResourceNotFoundException("Time off not found"));

        timeOffRepository.delete(timeOff);
    }
}
