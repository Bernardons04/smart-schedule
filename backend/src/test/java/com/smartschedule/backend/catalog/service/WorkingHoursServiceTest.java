package com.smartschedule.backend.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.catalog.dto.UpdateWorkingHoursRequest;
import com.smartschedule.backend.catalog.dto.WorkingHourIntervalDto;
import com.smartschedule.backend.catalog.dto.WorkingHourResponse;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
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
class WorkingHoursServiceTest {

    @Mock
    private WorkingHourRepository workingHourRepository;

    @Mock
    private ProfessionalRepository professionalRepository;

    @Mock
    private MembershipGuard membershipGuard;

    private Clock clock;
    private WorkingHoursServiceImpl service;

    private final UUID authId = UUID.randomUUID();
    private final UUID ownerUserId = UUID.randomUUID();
    private final UUID collabUserId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID profId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneId.of("UTC"));
        service = new WorkingHoursServiceImpl(workingHourRepository, professionalRepository, membershipGuard, clock);
    }

    @Test
    @DisplayName("Valid intervals with adjacent shifts [09:00-12:00) and [12:00-18:00) are accepted")
    void shouldAcceptAdjacentIntervals() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));

        List<WorkingHourIntervalDto> intervals = List.of(
                new WorkingHourIntervalDto(1, LocalTime.of(9, 0), LocalTime.of(12, 0)),
                new WorkingHourIntervalDto(1, LocalTime.of(12, 0), LocalTime.of(18, 0))
        );

        WorkingHourResponse response = service.updateWorkingHours(authId, orgId, profId, new UpdateWorkingHoursRequest(intervals));

        assertNotNull(response);
        assertEquals(2, response.intervals().size());
        verify(workingHourRepository).deleteAllByProfessionalId(profId);
        verify(workingHourRepository).saveAll(any());
    }

    @Test
    @DisplayName("Overlapping intervals on same day are rejected with BusinessRuleException (HTTP 422)")
    void shouldRejectOverlappingIntervals() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        List<WorkingHourIntervalDto> intervals = List.of(
                new WorkingHourIntervalDto(1, LocalTime.of(9, 0), LocalTime.of(13, 0)),
                new WorkingHourIntervalDto(1, LocalTime.of(12, 0), LocalTime.of(18, 0))
        );

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
                service.updateWorkingHours(authId, orgId, profId, new UpdateWorkingHoursRequest(intervals))
        );
        assertTrue(ex.getMessage().contains("Overlapping intervals"));
    }

    @Test
    @DisplayName("Interval with startTime >= endTime is rejected with BusinessRuleException (HTTP 422)")
    void shouldRejectStartTimeNotBeforeEndTime() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        List<WorkingHourIntervalDto> intervals = List.of(
                new WorkingHourIntervalDto(1, LocalTime.of(18, 0), LocalTime.of(9, 0))
        );

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
                service.updateWorkingHours(authId, orgId, profId, new UpdateWorkingHoursRequest(intervals))
        );
        assertTrue(ex.getMessage().contains("startTime"));
    }

    @Test
    @DisplayName("Invalid dayOfWeek (< 1 or > 7) is rejected with BusinessRuleException (HTTP 422)")
    void shouldRejectInvalidDayOfWeek() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        List<WorkingHourIntervalDto> intervals = List.of(
                new WorkingHourIntervalDto(8, LocalTime.of(9, 0), LocalTime.of(18, 0))
        );

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
                service.updateWorkingHours(authId, orgId, profId, new UpdateWorkingHoursRequest(intervals))
        );
        assertTrue(ex.getMessage().contains("dayOfWeek"));
    }

    @Test
    @DisplayName("Empty schedule is accepted and automatically deactivates an active professional")
    void shouldAcceptEmptyScheduleAndDeactivateActiveProfessional() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, true, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));

        WorkingHourResponse response = service.updateWorkingHours(
                authId, orgId, profId, new UpdateWorkingHoursRequest(List.of())
        );

        assertNotNull(response);
        assertTrue(response.intervals().isEmpty());
        assertFalse(prof.isActive(), "Professional must be automatically deactivated");
        verify(professionalRepository).save(prof);
    }

    @Test
    @DisplayName("COLLABORATOR cannot update working hours of another professional")
    void shouldPreventCollaboratorFromManagingOtherProfessionalSchedule() {
        MembershipEntity collabMembership = new MembershipEntity(
                new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(collabMembership);

        UUID otherUserId = UUID.randomUUID();
        ProfessionalEntity otherProf = new ProfessionalEntity(
                profId, orgId, otherUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId))
                .thenReturn(Optional.of(otherProf));

        assertThrows(NotOrganizationMemberException.class, () ->
                service.updateWorkingHours(authId, orgId, profId, new UpdateWorkingHoursRequest(List.of()))
        );
    }
}
