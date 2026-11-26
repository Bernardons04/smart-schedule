package com.smartschedule.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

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
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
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
class TimeOffServiceTest {

    @Mock
    private TimeOffRepository timeOffRepository;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private ProfessionalRepository professionalRepository;

    @Mock
    private MembershipGuard membershipGuard;

    private Clock clock;
    private TimeOffServiceImpl timeOffService;

    private UUID authId;
    private UUID orgId;
    private UUID profId;
    private UUID profUserId;

    @BeforeEach
    void setUp() {
        authId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        profId = UUID.randomUUID();
        profUserId = UUID.randomUUID();

        clock = Clock.systemUTC();
        timeOffService = new TimeOffServiceImpl(
            timeOffRepository,
            bookingRepository,
            professionalRepository,
            membershipGuard,
            clock
        );
    }

    @Test
    @DisplayName("Successfully creates time off when there are no conflicting occupied bookings")
    void createsTimeOffSuccessfully() {
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, profUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        Instant tStart = Instant.now().plusSeconds(3600);
        Instant tEnd   = tStart.plusSeconds(3600);

        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), eq(tStart), eq(tEnd)))
            .thenReturn(List.of());

        CreateTimeOffRequest req = new CreateTimeOffRequest(tStart, tEnd, "Folga médica");
        TimeOffResponse res = timeOffService.createTimeOff(authId, orgId, profId, req);

        assertNotNull(res);
        assertEquals(orgId, res.organizationId());
        assertEquals(profId, res.professionalId());
        assertEquals(tStart, res.startDateTime());
        assertEquals(tEnd, res.endDateTime());
        assertEquals("Folga médica", res.reason());
    }

    @Test
    @DisplayName("Rejects time off creation when conflicting occupied booking exists")
    void rejectsTimeOffOnOccupiedBooking() {
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, profUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        Instant tStart = Instant.now().plusSeconds(3600);
        Instant tEnd   = tStart.plusSeconds(3600);

        BookingEntity booking = new BookingEntity(UUID.randomUUID(), orgId, profId, UUID.randomUUID(), UUID.randomUUID(),
            tStart, tEnd, 5000, "Corte", 30, BookingStatus.CONFIRMED, null, null, Instant.now(), Instant.now());

        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), eq(tStart), eq(tEnd)))
            .thenReturn(List.of(booking));

        CreateTimeOffRequest req = new CreateTimeOffRequest(tStart, tEnd, "Folga médica");
        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            timeOffService.createTimeOff(authId, orgId, profId, req)
        );
        assertEquals("Não é possível bloquear o horário pois existem agendamentos ativos no período selecionado", ex.getMessage());
    }

    @Test
    @DisplayName("Successfully creates time off when caller is OWNER managing another professional")
    void createsTimeOffSuccessfullyAsOwnerForAnotherProfessional() {
        UUID ownerUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        Instant tStart = Instant.now().plusSeconds(3600);
        Instant tEnd   = tStart.plusSeconds(3600);

        when(bookingRepository.findOccupiedBookingsIntersecting(eq(orgId), eq(profId), any(), eq(tStart), eq(tEnd)))
            .thenReturn(List.of());

        CreateTimeOffRequest req = new CreateTimeOffRequest(tStart, tEnd, "Bloqueio administrativo");
        TimeOffResponse res = timeOffService.createTimeOff(authId, orgId, profId, req);

        assertNotNull(res);
        assertEquals(orgId, res.organizationId());
        assertEquals(profId, res.professionalId());
        assertEquals(tStart, res.startDateTime());
        assertEquals(tEnd, res.endDateTime());
        assertEquals("Bloqueio administrativo", res.reason());
    }

    @Test
    @DisplayName("Rejects time off creation (404) when COLLABORATOR tries to manage another professional's time off")
    void rejectsUnauthorizedCollaborator() {
        UUID otherUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, otherUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        Instant tStart = Instant.now().plusSeconds(3600);
        Instant tEnd   = tStart.plusSeconds(3600);

        CreateTimeOffRequest req = new CreateTimeOffRequest(tStart, tEnd, "Folga");
        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () ->
            timeOffService.createTimeOff(authId, orgId, profId, req)
        );
        assertEquals("Professional not found", ex.getMessage());
    }

    @Test
    @DisplayName("OWNER can list time offs for any professional")
    void ownerCanListTimeOffs() {
        UUID ownerUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId)).thenReturn(Optional.of(prof));

        Instant tStart = Instant.now().plusSeconds(3600);
        Instant tEnd = tStart.plusSeconds(3600);
        TimeOffEntity entity = new TimeOffEntity(UUID.randomUUID(), orgId, profId, tStart, tEnd, "Consulta", Instant.now());
        when(timeOffRepository.findAllByOrganizationIdAndProfessionalIdOrderByStartDateTimeAsc(orgId, profId))
            .thenReturn(List.of(entity));

        List<TimeOffResponse> result = timeOffService.getTimeOffs(authId, orgId, profId);
        assertEquals(1, result.size());
        assertEquals(profId, result.get(0).professionalId());
    }

    @Test
    @DisplayName("COLLABORATOR can list own time offs")
    void collaboratorCanListOwnTimeOffs() {
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, profUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId)).thenReturn(Optional.of(prof));

        when(timeOffRepository.findAllByOrganizationIdAndProfessionalIdOrderByStartDateTimeAsc(orgId, profId))
            .thenReturn(List.of());

        List<TimeOffResponse> result = timeOffService.getTimeOffs(authId, orgId, profId);
        assertNotNull(result);
    }

    @Test
    @DisplayName("COLLABORATOR listing another professional's time offs is rejected with 404")
    void collaboratorCannotListAnotherProfessionalsTimeOffs() {
        UUID otherUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, otherUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId)).thenReturn(Optional.of(prof));

        assertThrows(ResourceNotFoundException.class, () ->
            timeOffService.getTimeOffs(authId, orgId, profId));
    }

    @Test
    @DisplayName("OWNER can delete time off for any professional")
    void ownerCanDeleteTimeOff() {
        UUID ownerUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        UUID timeOffId = UUID.randomUUID();
        TimeOffEntity entity = new TimeOffEntity(timeOffId, orgId, profId, Instant.now(), Instant.now().plusSeconds(3600), null, Instant.now());
        when(timeOffRepository.findByIdAndOrganizationIdAndProfessionalId(timeOffId, orgId, profId))
            .thenReturn(Optional.of(entity));

        timeOffService.deleteTimeOff(authId, orgId, profId, timeOffId);
    }

    @Test
    @DisplayName("COLLABORATOR deletion of another professional's time off is rejected with 404")
    void collaboratorCannotDeleteAnotherProfessionalsTimeOff() {
        UUID otherUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, otherUserId), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        assertThrows(ResourceNotFoundException.class, () ->
            timeOffService.deleteTimeOff(authId, orgId, profId, UUID.randomUUID()));
    }

    @Test
    @DisplayName("Deletion of non-existent time off is rejected with 404")
    void deleteNonExistentTimeOff() {
        UUID ownerUserId = UUID.randomUUID();
        MembershipEntity caller = new MembershipEntity(new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now());
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(caller);

        ProfessionalEntity prof = new ProfessionalEntity(profId, orgId, profUserId, "Bio", true, Instant.now(), Instant.now());
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId)).thenReturn(Optional.of(prof));

        UUID nonExistentId = UUID.randomUUID();
        when(timeOffRepository.findByIdAndOrganizationIdAndProfessionalId(nonExistentId, orgId, profId))
            .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
            timeOffService.deleteTimeOff(authId, orgId, profId, nonExistentId));
    }
}
