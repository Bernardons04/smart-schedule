package com.smartschedule.backend.organization.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.PublicOrganizationResponse;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PublicOrganizationServiceTest {

    @Mock
    private OrganizationRepository organizationRepository;

    @Mock
    private ServiceRepository serviceRepository;

    @Mock
    private ProfessionalRepository professionalRepository;

    @Mock
    private MembershipRepository membershipRepository;

    @Mock
    private ProfessionalServiceRepository professionalServiceRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private PublicOrganizationServiceImpl publicOrganizationService;

    private UUID orgId;
    private String slug;

    @BeforeEach
    void setUp() {
        orgId = UUID.randomUUID();
        slug = "barbearia-vintage";
    }

    @Test
    @DisplayName("Throws ResourceNotFoundException when organization slug does not exist")
    void organizationNotFoundThrows404() {
        when(organizationRepository.findBySlug(slug)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
            publicOrganizationService.getPublicOrganizationBySlug(slug)
        );
    }

    @Test
    @DisplayName("Returns only active services and excludes inactive services")
    void returnsOnlyActiveServices() {
        OrganizationEntity org = new OrganizationEntity(
            orgId, "Barbearia Vintage", slug, "logo.png", "cover.png",
            "Rua A", "1199999999", 2, Instant.now(), Instant.now()
        );
        when(organizationRepository.findBySlug(slug)).thenReturn(Optional.of(org));

        UUID activeServiceId = UUID.randomUUID();
        ServiceEntity activeService = new ServiceEntity(
            activeServiceId, orgId, "Corte", "Desc", "img.png", 5000, "BRL", 30, true, Instant.now(), Instant.now()
        );

        when(serviceRepository.findAllByOrganizationIdAndIsActiveTrue(orgId)).thenReturn(List.of(activeService));
        when(professionalRepository.findAllByOrganizationId(orgId)).thenReturn(List.of());

        PublicOrganizationResponse response = publicOrganizationService.getPublicOrganizationBySlug(slug);

        assertNotNull(response);
        assertEquals("Barbearia Vintage", response.name());
        assertEquals(1, response.services().size());
        assertEquals(activeServiceId, response.services().get(0).id());
        assertTrue(response.professionals().isEmpty());
    }

    @Test
    @DisplayName("Excludes professionals without any active associated services")
    void excludesProfessionalsWithoutActiveServices() {
        OrganizationEntity org = new OrganizationEntity(
            orgId, "Barbearia Vintage", slug, null, null, null, null, 2, Instant.now(), Instant.now()
        );
        when(organizationRepository.findBySlug(slug)).thenReturn(Optional.of(org));

        UUID activeServiceId = UUID.randomUUID();
        ServiceEntity activeService = new ServiceEntity(
            activeServiceId, orgId, "Corte", null, null, 5000, "BRL", 30, true, Instant.now(), Instant.now()
        );
        when(serviceRepository.findAllByOrganizationIdAndIsActiveTrue(orgId)).thenReturn(List.of(activeService));

        UUID user1Id = UUID.randomUUID();
        UUID prof1Id = UUID.randomUUID();
        ProfessionalEntity prof1 = new ProfessionalEntity(prof1Id, orgId, user1Id, "Bio", true, Instant.now(), Instant.now());

        UUID user2Id = UUID.randomUUID();
        UUID prof2Id = UUID.randomUUID();
        ProfessionalEntity prof2 = new ProfessionalEntity(prof2Id, orgId, user2Id, "Bio 2", true, Instant.now(), Instant.now());

        when(professionalRepository.findAllByOrganizationId(orgId)).thenReturn(List.of(prof1, prof2));

        // Both have active membership
        MembershipEntity m1 = new MembershipEntity(new MembershipId(orgId, user1Id), MemberRole.COLLABORATOR, true, Instant.now());
        MembershipEntity m2 = new MembershipEntity(new MembershipId(orgId, user2Id), MemberRole.COLLABORATOR, true, Instant.now());
        when(membershipRepository.findActiveMembership(orgId, user1Id)).thenReturn(Optional.of(m1));
        when(membershipRepository.findActiveMembership(orgId, user2Id)).thenReturn(Optional.of(m2));

        // Prof1 has active service; Prof2 has ONLY inactive service ID
        UUID inactiveServiceId = UUID.randomUUID();
        when(professionalServiceRepository.findServiceIdsByProfessionalIdAndOrganizationId(prof1Id, orgId))
            .thenReturn(List.of(activeServiceId, inactiveServiceId));
        when(professionalServiceRepository.findServiceIdsByProfessionalIdAndOrganizationId(prof2Id, orgId))
            .thenReturn(List.of(inactiveServiceId));

        UserEntity user1 = new UserEntity(user1Id, UUID.randomUUID(), "prof1@test.com", "João Prof", "avatar.png", null, Instant.now(), Instant.now());
        when(userRepository.findById(user1Id)).thenReturn(Optional.of(user1));

        PublicOrganizationResponse response = publicOrganizationService.getPublicOrganizationBySlug(slug);

        // Only Prof1 should be returned, and its serviceIds must contain ONLY the active service ID!
        assertEquals(1, response.professionals().size());
        assertEquals(prof1Id, response.professionals().get(0).id());
        assertEquals("João Prof", response.professionals().get(0).name());
        assertEquals(List.of(activeServiceId), response.professionals().get(0).serviceIds());
    }

    @Test
    @DisplayName("Excludes professionals with inactive membership or inactive professional flag")
    void excludesInactiveProfessionalsOrMembers() {
        OrganizationEntity org = new OrganizationEntity(
            orgId, "Barbearia Vintage", slug, null, null, null, null, 2, Instant.now(), Instant.now()
        );
        when(organizationRepository.findBySlug(slug)).thenReturn(Optional.of(org));

        UUID activeServiceId = UUID.randomUUID();
        ServiceEntity activeService = new ServiceEntity(
            activeServiceId, orgId, "Corte", null, null, 5000, "BRL", 30, true, Instant.now(), Instant.now()
        );
        when(serviceRepository.findAllByOrganizationIdAndIsActiveTrue(orgId)).thenReturn(List.of(activeService));

        // Prof 1 is inactive
        UUID user1Id = UUID.randomUUID();
        ProfessionalEntity prof1 = new ProfessionalEntity(UUID.randomUUID(), orgId, user1Id, "Bio", false, Instant.now(), Instant.now());

        // Prof 2 is active but membership is inactive
        UUID user2Id = UUID.randomUUID();
        ProfessionalEntity prof2 = new ProfessionalEntity(UUID.randomUUID(), orgId, user2Id, "Bio 2", true, Instant.now(), Instant.now());

        when(professionalRepository.findAllByOrganizationId(orgId)).thenReturn(List.of(prof1, prof2));
        when(membershipRepository.findActiveMembership(orgId, user2Id)).thenReturn(Optional.empty());

        PublicOrganizationResponse response = publicOrganizationService.getPublicOrganizationBySlug(slug);

        assertTrue(response.professionals().isEmpty());
    }
}
