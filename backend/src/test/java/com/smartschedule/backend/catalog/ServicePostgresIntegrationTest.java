package com.smartschedule.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.UpdateServiceRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.service.CatalogService;
import com.smartschedule.backend.catalog.service.StorageService;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import com.smartschedule.backend.organization.service.OrganizationService;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("local")
class ServicePostgresIntegrationTest {

    private static final String PG_URL = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String APP_USER = "smartschedule_app";
    private static final String APP_PASS = "postgres";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> PG_URL);
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASS);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.user", () -> FLYWAY_USER);
        registry.add("spring.flyway.password", () -> FLYWAY_PASS);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private ProfessionalRepository professionalRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private StorageService storageService;

    private UUID ownerAuthId;
    private UUID outsiderAuthId;
    private UUID collaboratorAuthId;
    private OrganizationResponse organization;

    @BeforeEach
    void setUp() {
        serviceRepository.deleteAll();
        professionalRepository.deleteAll();
        membershipRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();

        ownerAuthId = UUID.randomUUID();
        outsiderAuthId = UUID.randomUUID();
        collaboratorAuthId = UUID.randomUUID();

        userRepository.save(new UserEntity(UUID.randomUUID(), ownerAuthId, "owner@service-it.com", "Owner", null, null, Instant.now(), Instant.now()));
        userRepository.save(new UserEntity(UUID.randomUUID(), outsiderAuthId, "outsider@service-it.com", "Outsider", null, null, Instant.now(), Instant.now()));

        organization = organizationService.createOrganization(
                ownerAuthId,
                new CreateOrganizationRequest("Barbearia VIP", null, null, null, null, 2)
        );

        userRepository.save(new UserEntity(UUID.randomUUID(), collaboratorAuthId, "collab@service-it.com", "Collab", null, null, Instant.now(), Instant.now()));
        organizationService.inviteMember(ownerAuthId, organization.id(), new InviteMemberRequest("collab@service-it.com"));
    }

    @Test
    @DisplayName("Complete CRUD lifecycle of service by OWNER")
    void shouldPerformCompleteServiceCrud() {
        // 1. Create service
        CreateServiceRequest createReq = new CreateServiceRequest(
                "Barba Terapia",
                "Toalha quente e massagem facial",
                4500,
                "BRL",
                45
        );
        ServiceResponse created = catalogService.createService(ownerAuthId, organization.id(), createReq);

        assertNotNull(created.id());
        assertEquals("Barba Terapia", created.name());
        assertEquals(4500, created.priceCents());
        assertEquals(45, created.durationMinutes());
        assertTrue(created.isActive());

        // 2. Read service
        ServiceResponse fetched = catalogService.getService(ownerAuthId, organization.id(), created.id());
        assertEquals(created.id(), fetched.id());

        // 3. Update service
        UpdateServiceRequest updateReq = new UpdateServiceRequest(
                "Barba Terapia Premium",
                "Incluso óleo especial",
                5000,
                "BRL",
                50
        );
        ServiceResponse updated = catalogService.updateService(ownerAuthId, organization.id(), created.id(), updateReq);
        assertEquals("Barba Terapia Premium", updated.name());
        assertEquals(5000, updated.priceCents());
        assertEquals(50, updated.durationMinutes());

        // 4. Deactivate service
        catalogService.deactivateService(ownerAuthId, organization.id(), created.id());
        ServiceResponse deactivated = catalogService.getService(ownerAuthId, organization.id(), created.id());
        assertFalse(deactivated.isActive());

        // 5. Reactivate service via status patch
        ServiceResponse reactivated = catalogService.updateServiceStatus(
                ownerAuthId, organization.id(), created.id(), new UpdateServiceStatusRequest(true)
        );
        assertTrue(reactivated.isActive());

        // 6. List activeOnly
        List<ServiceResponse> activeList = catalogService.listServices(ownerAuthId, organization.id(), true);
        assertEquals(1, activeList.size());
    }

    @Test
    @DisplayName("Multi-tenant isolation: non-member cannot access service")
    void shouldEnforceMultiTenantIsolation() {
        ServiceResponse service = catalogService.createService(
                ownerAuthId,
                organization.id(),
                new CreateServiceRequest("Corte Simples", null, 3000, "BRL", 30)
        );

        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.getService(outsiderAuthId, organization.id(), service.id())
        );

        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.createService(outsiderAuthId, organization.id(), new CreateServiceRequest("Hack", null, 1000, "BRL", 15))
        );
    }

    @Test
    @DisplayName("Role authorization: COLLABORATOR cannot mutate service (HTTP 404 / NotOrganizationMemberException)")
    void shouldPreventCollaboratorFromMutatingServices() {
        ServiceResponse service = catalogService.createService(
                ownerAuthId,
                organization.id(),
                new CreateServiceRequest("Corte Degradê", null, 3500, "BRL", 30)
        );

        // COLLABORATOR can read
        ServiceResponse read = catalogService.getService(collaboratorAuthId, organization.id(), service.id());
        assertNotNull(read);

        // COLLABORATOR cannot create
        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.createService(collaboratorAuthId, organization.id(), new CreateServiceRequest("Tentativa", null, 2000, "BRL", 20))
        );

        // COLLABORATOR cannot update
        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.updateService(collaboratorAuthId, organization.id(), service.id(), new UpdateServiceRequest("Edit", null, 2000, "BRL", 20))
        );

        // COLLABORATOR cannot deactivate
        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.deactivateService(collaboratorAuthId, organization.id(), service.id())
        );

        // COLLABORATOR cannot update status
        assertThrows(NotOrganizationMemberException.class, () ->
                catalogService.updateServiceStatus(collaboratorAuthId, organization.id(), service.id(), new UpdateServiceStatusRequest(false))
        );
    }

    @Test
    @DisplayName("Upload service image with storage delegation and magic bytes check")
    void shouldUploadServiceImage() {
        ServiceResponse service = catalogService.createService(
                ownerAuthId,
                organization.id(),
                new CreateServiceRequest("Corte com Foto", null, 4000, "BRL", 30)
        );

        byte[] validJpeg = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0, 0, 0, 0, 0};

        when(storageService.uploadFile(eq("service-images"), any(), any(InputStream.class), eq("image/jpeg"), eq((long) validJpeg.length)))
                .thenReturn("https://storage.supabase.co/storage/v1/object/public/service-images/org/svc/image.jpg");

        ServiceResponse response = catalogService.uploadServiceImage(
                ownerAuthId,
                organization.id(),
                service.id(),
                validJpeg,
                "image/jpeg"
        );

        assertNotNull(response.imageUrl());
        assertTrue(response.imageUrl().contains("image.jpg"));
        verify(storageService).uploadFile(eq("service-images"), any(), any(InputStream.class), eq("image/jpeg"), eq((long) validJpeg.length));
    }
}
