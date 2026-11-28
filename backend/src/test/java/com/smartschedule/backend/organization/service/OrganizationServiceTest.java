package com.smartschedule.backend.organization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.dto.UpdateOrganizationRequest;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private MembershipRepository membershipRepository;
    @Mock
    private ProfessionalRepository professionalRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationTxService txService;
    @Mock
    private SlugService slugService;
    @Mock
    private MembershipGuard membershipGuard;
    @Mock
    private com.smartschedule.backend.catalog.service.StorageService storageService;

    private final Clock clock = new TimeConfig().clock();
    private OrganizationService organizationService;

    @BeforeEach
    void setUp() {
        organizationService = new OrganizationServiceImpl(
            organizationRepository,
            membershipRepository,
            professionalRepository,
            userRepository,
            txService,
            slugService,
            membershipGuard,
            storageService,
            clock
        );
    }

    @Test
    void shouldCreateOrganizationWithAtomicOwnerAndProfessional() {
        UUID authId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserEntity ownerUser = new UserEntity(userId, authId, "owner@example.com", "Owner", null, null, Instant.now(clock), Instant.now(clock));

        CreateOrganizationRequest request = new CreateOrganizationRequest("Minha Barbearia", null, null, null, null, 2);

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(ownerUser));
        when(slugService.generateBaseSlug("Minha Barbearia")).thenReturn("minha-barbearia");
        when(slugService.isReserved("minha-barbearia")).thenReturn(false);

        OrganizationEntity createdOrg = new OrganizationEntity(
            UUID.randomUUID(), "Minha Barbearia", "minha-barbearia", null, null, null, null, 2, Instant.now(clock), Instant.now(clock)
        );

        when(txService.tryCreateOrganization(any(), eq("Minha Barbearia"), eq("minha-barbearia"), any(), any(), any(), any(), eq(2), eq(userId), any()))
            .thenReturn(createdOrg);

        OrganizationResponse response = organizationService.createOrganization(authId, request);

        assertNotNull(response);
        assertEquals("minha-barbearia", response.slug());
        assertEquals(MemberRole.OWNER, response.role());
    }

    @Test
    void shouldInviteCollaboratorByEmailWithFixedRole() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();

        InviteMemberRequest request = new InviteMemberRequest("collab@example.com");

        UserEntity user = new UserEntity(targetUserId, null, "collab@example.com", "collab@example.com", null, null, Instant.now(clock), Instant.now(clock));

        when(membershipGuard.requireOwner(orgId, authId)).thenReturn(new MembershipEntity(new MembershipId(orgId, UUID.randomUUID()), MemberRole.OWNER, true, Instant.now(clock)));
        when(userRepository.findByEmail("collab@example.com")).thenReturn(Optional.of(user));
        when(membershipRepository.findById(new MembershipId(orgId, targetUserId))).thenReturn(Optional.empty());
        when(professionalRepository.findByOrganizationIdAndUserId(orgId, targetUserId)).thenReturn(Optional.empty());

        MemberResponse member = organizationService.inviteMember(authId, orgId, request);

        assertNotNull(member);
        assertEquals(MemberRole.COLLABORATOR, member.role());
        verify(membershipRepository).save(any(MembershipEntity.class));
        verify(professionalRepository).save(any(ProfessionalEntity.class));
    }

    @Test
    void shouldPreventSelfDeactivation() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(organizationRepository.findByIdForUpdate(orgId)).thenReturn(Optional.of(new OrganizationEntity()));
        when(membershipGuard.requireOwner(orgId, authId)).thenReturn(new MembershipEntity(new MembershipId(orgId, userId), MemberRole.OWNER, true, Instant.now(clock)));
        when(membershipRepository.findById(new MembershipId(orgId, userId))).thenReturn(Optional.of(new MembershipEntity(new MembershipId(orgId, userId), MemberRole.OWNER, true, Instant.now(clock))));

        assertThrows(BusinessRuleException.class, () -> organizationService.deactivateMember(authId, orgId, userId));
    }

    @Test
    void shouldPreventDeactivationOfLastActiveOwner() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID requesterId = UUID.randomUUID();
        UUID targetOwnerId = UUID.randomUUID();

        when(organizationRepository.findByIdForUpdate(orgId)).thenReturn(Optional.of(new OrganizationEntity()));
        when(membershipGuard.requireOwner(orgId, authId)).thenReturn(new MembershipEntity(new MembershipId(orgId, requesterId), MemberRole.OWNER, true, Instant.now(clock)));
        when(membershipRepository.findById(new MembershipId(orgId, targetOwnerId))).thenReturn(Optional.of(new MembershipEntity(new MembershipId(orgId, targetOwnerId), MemberRole.OWNER, true, Instant.now(clock))));
        when(membershipRepository.countByOrganizationIdAndRoleAndIsActiveTrue(orgId, MemberRole.OWNER)).thenReturn(1L);

        assertThrows(BusinessRuleException.class, () -> organizationService.deactivateMember(authId, orgId, targetOwnerId));
    }

    @Test
    void shouldRejectAccessForNonMemberWithNotFound() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        when(membershipGuard.requireActiveMember(orgId, authId)).thenThrow(new NotOrganizationMemberException("Not a member"));

        assertThrows(NotOrganizationMemberException.class, () -> organizationService.getOrganization(authId, orgId));
    }

    @Test
    void shouldUpdateOrganizationBrandingWithValidValues() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        OrganizationEntity existingOrg = new OrganizationEntity(
            orgId, "Barbearia", "barbearia", null, null, null, null, 2, Instant.now(clock), Instant.now(clock)
        );

        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(existingOrg));
        when(organizationRepository.save(any(OrganizationEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateOrganizationRequest request = new UpdateOrganizationRequest(
            null, null, null, null, null, null, "#AABBCC", "light"
        );

        OrganizationResponse updated = organizationService.updateOrganization(authId, orgId, request);

        assertEquals("#AABBCC", updated.primaryColor());
        assertEquals("light", updated.themeMode());
        assertEquals("#AABBCC", existingOrg.getPrimaryColor());
        assertEquals("light", existingOrg.getThemeMode());
    }

    @Test
    void shouldRejectInvalidThemeModeInService() {
        UUID authId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        OrganizationEntity existingOrg = new OrganizationEntity(
            orgId, "Barbearia", "barbearia", null, null, null, null, 2, Instant.now(clock), Instant.now(clock)
        );

        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(existingOrg));

        UpdateOrganizationRequest request = new UpdateOrganizationRequest(
            null, null, null, null, null, null, null, "invalid-theme"
        );

        assertThrows(BusinessRuleException.class, () -> organizationService.updateOrganization(authId, orgId, request));
    }
}
