package com.smartschedule.backend.catalog.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.dto.SyncProfessionalServicesRequest;
import com.smartschedule.backend.catalog.dto.UpdateProfessionalRequest;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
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
class ProfessionalCatalogServiceTest {

    @Mock
    private ProfessionalRepository professionalRepository;

    @Mock
    private ProfessionalServiceRepository professionalServiceRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private WorkingHourRepository workingHourRepository;

    @Mock
    private MembershipRepository membershipRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MembershipGuard membershipGuard;

    @Mock
    private ProfessionalSyncTxService syncTxService;

    private Clock clock;
    private ProfessionalCatalogServiceImpl service;

    private final UUID authId = UUID.randomUUID();
    private final UUID ownerUserId = UUID.randomUUID();
    private final UUID collabUserId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID profId = UUID.randomUUID();
    private final UUID serviceId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneId.of("UTC"));
        service = new ProfessionalCatalogServiceImpl(
                professionalRepository,
                professionalServiceRepository,
                serviceRepository,
                workingHourRepository,
                membershipRepository,
                userRepository,
                membershipGuard,
                syncTxService,
                clock
        );
    }

    @Test
    @DisplayName("Activation fails if membership is inactive (readiness rule 1)")
    void shouldFailActivationWhenMembershipInactive() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));

        // Inactive membership for the professional
        when(membershipRepository.findById(new MembershipId(orgId, collabUserId)))
                .thenReturn(Optional.empty());

        assertThrows(BusinessRuleException.class, () ->
                service.updateProfessional(authId, orgId, profId, new UpdateProfessionalRequest(null, true))
        );
    }

    @Test
    @DisplayName("Activation fails if professional has no active associated services (readiness rule 2)")
    void shouldFailActivationWhenNoActiveServices() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));

        MembershipEntity collabMembership = new MembershipEntity(
                new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now(clock)
        );
        when(membershipRepository.findById(new MembershipId(orgId, collabUserId)))
                .thenReturn(Optional.of(collabMembership));

        when(professionalServiceRepository.hasActiveServiceAssociated(profId, orgId)).thenReturn(false);

        assertThrows(BusinessRuleException.class, () ->
                service.updateProfessional(authId, orgId, profId, new UpdateProfessionalRequest(null, true))
        );
    }

    @Test
    @DisplayName("Activation fails if professional has no working hours configured (readiness rule 3)")
    void shouldFailActivationWhenNoWorkingHours() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));

        MembershipEntity collabMembership = new MembershipEntity(
                new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now(clock)
        );
        when(membershipRepository.findById(new MembershipId(orgId, collabUserId)))
                .thenReturn(Optional.of(collabMembership));

        when(professionalServiceRepository.hasActiveServiceAssociated(profId, orgId)).thenReturn(true);
        when(workingHourRepository.countByProfessionalId(profId)).thenReturn(0L);

        assertThrows(BusinessRuleException.class, () ->
                service.updateProfessional(authId, orgId, profId, new UpdateProfessionalRequest(null, true))
        );
    }

    @Test
    @DisplayName("Activation succeeds when all 3 readiness rules are satisfied")
    void shouldActivateWhenReadinessTriadSatisfied() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalEntity prof = new ProfessionalEntity(
                profId, orgId, collabUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationIdForUpdate(profId, orgId))
                .thenReturn(Optional.of(prof));
        when(professionalRepository.save(any(ProfessionalEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        MembershipEntity collabMembership = new MembershipEntity(
                new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now(clock)
        );
        when(membershipRepository.findById(new MembershipId(orgId, collabUserId)))
                .thenReturn(Optional.of(collabMembership));

        when(professionalServiceRepository.hasActiveServiceAssociated(profId, orgId)).thenReturn(true);
        when(workingHourRepository.countByProfessionalId(profId)).thenReturn(2L);

        UserEntity user = new UserEntity(collabUserId, UUID.randomUUID(), "c@c.com", "Collab", null, null, Instant.now(clock), Instant.now(clock));
        when(userRepository.findById(collabUserId)).thenReturn(Optional.of(user));

        ProfessionalResponse response = service.updateProfessional(authId, orgId, profId, new UpdateProfessionalRequest(null, true));

        assertTrue(response.isActive());
        verify(professionalRepository).save(prof);
    }

    @Test
    @DisplayName("COLLABORATOR cannot manage services of another professional")
    void shouldPreventCollaboratorFromManagingOtherProfessional() {
        MembershipEntity collabMembership = new MembershipEntity(
                new MembershipId(orgId, collabUserId), MemberRole.COLLABORATOR, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(collabMembership);

        // Different professional belonging to another user
        UUID otherUserId = UUID.randomUUID();
        ProfessionalEntity otherProf = new ProfessionalEntity(
                profId, orgId, otherUserId, null, false, Instant.now(clock), Instant.now(clock)
        );
        when(professionalRepository.findByIdAndOrganizationId(profId, orgId))
                .thenReturn(Optional.of(otherProf));

        assertThrows(NotOrganizationMemberException.class, () ->
                service.syncServices(authId, orgId, profId, new SyncProfessionalServicesRequest(List.of(serviceId)))
        );
    }

    @Test
    @DisplayName("Syncing services delegates to syncTxService under OWNER access")
    void shouldDelegateSyncServicesToSyncTxService() {
        MembershipEntity ownerMembership = new MembershipEntity(
                new MembershipId(orgId, ownerUserId), MemberRole.OWNER, true, Instant.now(clock)
        );
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        ProfessionalResponse expectedResponse = new ProfessionalResponse(
                profId, orgId, collabUserId, "Collab", "c@c.com", null, null, false, List.of(), Instant.now(clock), Instant.now(clock)
        );
        when(syncTxService.executeSyncServicesUnderLocks(orgId, profId, List.of()))
                .thenReturn(expectedResponse);

        ProfessionalResponse response = service.syncServices(authId, orgId, profId, new SyncProfessionalServicesRequest(List.of()));

        assertEquals(expectedResponse, response);
        verify(syncTxService).executeSyncServicesUnderLocks(orgId, profId, List.of());
    }
}
