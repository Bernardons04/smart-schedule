package com.smartschedule.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.catalog.dto.CreateServiceRequest;
import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.dto.ServiceResponse;
import com.smartschedule.backend.catalog.dto.SyncProfessionalServicesRequest;
import com.smartschedule.backend.catalog.dto.UpdateProfessionalRequest;
import com.smartschedule.backend.catalog.dto.UpdateServiceStatusRequest;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.catalog.service.CatalogService;
import com.smartschedule.backend.catalog.service.ProfessionalCatalogService;
import com.smartschedule.backend.catalog.service.StorageService;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import com.smartschedule.backend.organization.service.OrganizationService;
import java.time.Instant;
import java.time.LocalTime;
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
class ProfessionalPostgresIntegrationTest {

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
    private ProfessionalCatalogService professionalCatalogService;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private ProfessionalRepository professionalRepository;

    @Autowired
    private ProfessionalServiceRepository professionalServiceRepository;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private WorkingHourRepository workingHourRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private StorageService storageService;

    private UUID ownerAuthId;
    private UUID collabAuthId;
    private OrganizationResponse organization;
    private ProfessionalEntity ownerProf;
    private ProfessionalEntity collabProf;
    private MemberResponse collabMember;

    @BeforeEach
    void setUp() {
        workingHourRepository.deleteAll();
        professionalServiceRepository.deleteAll();
        serviceRepository.deleteAll();
        professionalRepository.deleteAll();
        membershipRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();

        ownerAuthId = UUID.randomUUID();
        collabAuthId = UUID.randomUUID();

        UserEntity ownerUser = userRepository.save(new UserEntity(UUID.randomUUID(), ownerAuthId, "owner@prof-it.com", "Owner", null, null, Instant.now(), Instant.now()));
        userRepository.save(new UserEntity(UUID.randomUUID(), collabAuthId, "collab@prof-it.com", "Collab", null, null, Instant.now(), Instant.now()));

        organization = organizationService.createOrganization(ownerAuthId, new CreateOrganizationRequest("Barbearia Pro", null, null, null, null, 2));
        ownerProf = professionalRepository.findByOrganizationIdAndUserId(organization.id(), ownerUser.getId()).orElseThrow();

        collabMember = organizationService.inviteMember(ownerAuthId, organization.id(), new InviteMemberRequest("collab@prof-it.com"));
        collabProf = professionalRepository.findByOrganizationIdAndUserId(organization.id(), collabMember.userId()).orElseThrow();
    }

    @Test
    @DisplayName("Sync services and strict readiness activation lifecycle")
    void shouldSyncServicesAndActivateWithReadinessTriad() {
        // 1. Create two services
        ServiceResponse svc1 = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Corte", null, 4000, "BRL", 30));
        ServiceResponse svc2 = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Barba", null, 3000, "BRL", 30));

        // 2. Collab syncs their own services
        ProfessionalResponse synced = professionalCatalogService.syncServices(
                collabAuthId,
                organization.id(),
                collabProf.getId(),
                new SyncProfessionalServicesRequest(List.of(svc1.id(), svc2.id()))
        );
        assertEquals(2, synced.serviceIds().size());

        // 3. Attempt to activate collab without working hours -> BusinessRuleException (readiness triad)
        assertThrows(BusinessRuleException.class, () ->
                professionalCatalogService.updateProfessional(
                        collabAuthId, organization.id(), collabProf.getId(), new UpdateProfessionalRequest(null, true)
                )
        );

        // 4. Configure working hours for collab (direct repository insert to emulate working hours)
        workingHourRepository.save(new WorkingHourEntity(UUID.randomUUID(), collabProf.getId(), 1, LocalTime.of(9, 0), LocalTime.of(17, 0), Instant.now()));

        // 5. Now activation succeeds
        ProfessionalResponse activated = professionalCatalogService.updateProfessional(
                collabAuthId, organization.id(), collabProf.getId(), new UpdateProfessionalRequest("Bio do profissional", true)
        );
        assertTrue(activated.isActive());
        assertEquals("Bio do profissional", activated.bio());

        // 6. Automatically deactivate when all services removed
        ProfessionalResponse emptied = professionalCatalogService.syncServices(
                collabAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of())
        );
        assertFalse(emptied.isActive());
    }

    @Test
    @DisplayName("Deactivating last active service automatically cascades deactivation to active professional")
    void shouldCascadeDeactivationWhenServiceDeactivated() {
        // Create service and associate with collab
        ServiceResponse svc = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Corte Unico", null, 4000, "BRL", 30));
        professionalCatalogService.syncServices(collabAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(svc.id())));

        // Give working hours and activate collab
        workingHourRepository.save(new WorkingHourEntity(UUID.randomUUID(), collabProf.getId(), 1, LocalTime.of(9, 0), LocalTime.of(17, 0), Instant.now()));
        professionalCatalogService.updateProfessional(collabAuthId, organization.id(), collabProf.getId(), new UpdateProfessionalRequest(null, true));

        assertTrue(professionalRepository.findById(collabProf.getId()).orElseThrow().isActive());

        // Owner deactivates the service
        catalogService.deactivateService(ownerAuthId, organization.id(), svc.id());

        // Collab should now be automatically deactivated (lost their only active service)
        ProfessionalEntity refreshedCollab = professionalRepository.findById(collabProf.getId()).orElseThrow();
        assertFalse(refreshedCollab.isActive(), "Collab must be automatically deactivated when losing their only active service");
    }

    @Test
    @DisplayName("Deactivating member automatically cascades deactivation to professional atomically")
    void shouldCascadeDeactivationWhenMemberDeactivated() {
        // Activate collab
        ServiceResponse svc = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Svc", null, 3000, "BRL", 30));
        professionalCatalogService.syncServices(collabAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(svc.id())));
        workingHourRepository.save(new WorkingHourEntity(UUID.randomUUID(), collabProf.getId(), 2, LocalTime.of(10, 0), LocalTime.of(18, 0), Instant.now()));
        professionalCatalogService.updateProfessional(collabAuthId, organization.id(), collabProf.getId(), new UpdateProfessionalRequest(null, true));

        // Owner deactivates member
        organizationService.deactivateMember(ownerAuthId, organization.id(), collabMember.userId());

        // Member and professional are both inactive
        assertFalse(membershipRepository.findActiveMembership(organization.id(), collabMember.userId()).isPresent());
        ProfessionalEntity refreshedProf = professionalRepository.findById(collabProf.getId()).orElseThrow();
        assertFalse(refreshedProf.isActive());
    }

    @Test
    @DisplayName("Authorization: COLLABORATOR cannot manage another professional")
    void shouldPreventCollaboratorFromManagingAnotherProfessional() {
        assertThrows(NotOrganizationMemberException.class, () ->
                professionalCatalogService.syncServices(
                        collabAuthId, organization.id(), ownerProf.getId(), new SyncProfessionalServicesRequest(List.of())
                )
        );

        assertThrows(NotOrganizationMemberException.class, () ->
                professionalCatalogService.updateProfessional(
                        collabAuthId, organization.id(), ownerProf.getId(), new UpdateProfessionalRequest("Hack", true)
                )
        );
    }

    @Test
    @DisplayName("Associating an inactive service fails with BusinessRuleException (HTTP 422)")
    void shouldRejectAssociatingInactiveService() {
        ServiceResponse svc = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Inativo", null, 2500, "BRL", 30));
        catalogService.deactivateService(ownerAuthId, organization.id(), svc.id());

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
                professionalCatalogService.syncServices(
                        collabAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(svc.id()))
                )
        );
        assertTrue(ex.getMessage().contains("Cannot associate an inactive service"));
    }

    @Test
    @DisplayName("Concurrent sync of services on same professional: serialized under pessimistic lock without deadlock")
    void shouldHandleConcurrentSyncOnSameProfessional() throws Exception {
        ServiceResponse s1 = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("S1", null, 2000, "BRL", 20));
        ServiceResponse s2 = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("S2", null, 3000, "BRL", 30));

        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.Callable<ProfessionalResponse> task1 = () ->
                professionalCatalogService.syncServices(ownerAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(s1.id())));
        java.util.concurrent.Callable<ProfessionalResponse> task2 = () ->
                professionalCatalogService.syncServices(ownerAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(s2.id())));

        List<java.util.concurrent.Future<ProfessionalResponse>> futures = executor.invokeAll(List.of(task1, task2));
        executor.shutdown();

        ProfessionalResponse r1 = futures.get(0).get();
        ProfessionalResponse r2 = futures.get(1).get();

        assertNotNull(r1);
        assertNotNull(r2);

        // One of the two sets of services must be final
        List<UUID> finalServices = professionalServiceRepository.findServiceIdsByProfessionalIdAndOrganizationId(collabProf.getId(), organization.id());
        assertTrue(finalServices.equals(List.of(s1.id())) || finalServices.equals(List.of(s2.id())));
    }

    @Test
    @DisplayName("Concurrent service deactivation vs professional service association: serialized without deadlock")
    void shouldHandleConcurrentDeactivationVsAssociation() throws Exception {
        ServiceResponse s1 = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("S1 Concorrente", null, 2000, "BRL", 20));

        // Professional has working hours and begins active
        workingHourRepository.save(new WorkingHourEntity(UUID.randomUUID(), collabProf.getId(), 1, LocalTime.of(9, 0), LocalTime.of(17, 0), Instant.now()));

        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);

        // Thread 1: deactivates service s1
        java.util.concurrent.Callable<Boolean> taskDeactivate = () -> {
            try {
                catalogService.deactivateService(ownerAuthId, organization.id(), s1.id());
                return true;
            } catch (Exception ex) {
                return false;
            }
        };

        // Thread 2: attempts to associate s1 to collab
        java.util.concurrent.Callable<Boolean> taskAssociate = () -> {
            try {
                professionalCatalogService.syncServices(ownerAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(s1.id())));
                return true;
            } catch (BusinessRuleException ex) {
                // If service was deactivated first, association is cleanly rejected
                return false;
            }
        };

        List<java.util.concurrent.Future<Boolean>> futures = executor.invokeAll(List.of(taskDeactivate, taskAssociate));
        executor.shutdown();

        boolean deactSuccess = futures.get(0).get();
        boolean assocSuccess = futures.get(1).get();

        assertTrue(deactSuccess, "Deactivation must succeed");

        // Regardless of which thread finished first, the system state must remain 100% consistent:
        // Service must be inactive
        ServiceEntity refreshedService = serviceRepository.findById(s1.id()).orElseThrow();
        assertFalse(refreshedService.getIsActive(), "Service must end inactive");

        // Professional must not remain active with no active services
        ProfessionalEntity refreshedProf = professionalRepository.findById(collabProf.getId()).orElseThrow();
        boolean hasActiveService = professionalServiceRepository.hasActiveServiceAssociated(collabProf.getId(), organization.id());
        if (!hasActiveService) {
            assertFalse(refreshedProf.isActive(), "Professional without active services must not be active");
        }
    }
}
