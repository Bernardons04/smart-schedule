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
import com.smartschedule.backend.catalog.dto.UpdateWorkingHoursRequest;
import com.smartschedule.backend.catalog.dto.WorkingHourIntervalDto;
import com.smartschedule.backend.catalog.dto.WorkingHourResponse;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.catalog.service.CatalogService;
import com.smartschedule.backend.catalog.service.ProfessionalCatalogService;
import com.smartschedule.backend.catalog.service.StorageService;
import com.smartschedule.backend.catalog.service.WorkingHoursService;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class WorkingHoursPostgresIntegrationTest {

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
    private WorkingHoursService workingHoursService;

    @Autowired
    private ProfessionalCatalogService professionalCatalogService;

    @Autowired
    private CatalogService catalogService;

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private WorkingHourRepository workingHourRepository;

    @Autowired
    private ProfessionalServiceRepository professionalServiceRepository;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private ProfessionalRepository professionalRepository;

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

        UserEntity ownerUser = userRepository.save(new UserEntity(UUID.randomUUID(), ownerAuthId, "owner@wh-it.com", "Owner", null, null, Instant.now(), Instant.now()));
        userRepository.save(new UserEntity(UUID.randomUUID(), collabAuthId, "collab@wh-it.com", "Collab", null, null, Instant.now(), Instant.now()));

        organization = organizationService.createOrganization(ownerAuthId, new CreateOrganizationRequest("Barbearia Horarios", null, null, null, null, 2));
        ownerProf = professionalRepository.findByOrganizationIdAndUserId(organization.id(), ownerUser.getId()).orElseThrow();

        collabMember = organizationService.inviteMember(ownerAuthId, organization.id(), new InviteMemberRequest("collab@wh-it.com"));
        collabProf = professionalRepository.findByOrganizationIdAndUserId(organization.id(), collabMember.userId()).orElseThrow();
    }

    @Test
    @DisplayName("Complete CRUD lifecycle of working hours schedule under lock")
    void shouldPerformCompleteWorkingHoursLifecycle() {
        // 1. Initial query returns empty
        WorkingHourResponse initial = workingHoursService.getWorkingHours(collabAuthId, organization.id(), collabProf.getId());
        assertTrue(initial.intervals().isEmpty());

        // 2. Collab sets multiple shifts per day including adjacent intervals
        List<WorkingHourIntervalDto> intervals = List.of(
                new WorkingHourIntervalDto(1, LocalTime.of(9, 0), LocalTime.of(12, 0)),
                new WorkingHourIntervalDto(1, LocalTime.of(13, 0), LocalTime.of(18, 0)),
                new WorkingHourIntervalDto(2, LocalTime.of(8, 0), LocalTime.of(12, 0)),
                new WorkingHourIntervalDto(2, LocalTime.of(12, 0), LocalTime.of(17, 0)) // Adjacent shift
        );

        WorkingHourResponse updated = workingHoursService.updateWorkingHours(
                collabAuthId, organization.id(), collabProf.getId(), new UpdateWorkingHoursRequest(intervals)
        );
        assertEquals(4, updated.intervals().size());

        // 3. Persisted in database
        long count = workingHourRepository.countByProfessionalId(collabProf.getId());
        assertEquals(4, count);

        // 4. Owner associates active service and activates professional
        ServiceResponse svc = catalogService.createService(ownerAuthId, organization.id(), new CreateServiceRequest("Corte", null, 4000, "BRL", 30));
        professionalCatalogService.syncServices(ownerAuthId, organization.id(), collabProf.getId(), new SyncProfessionalServicesRequest(List.of(svc.id())));
        professionalCatalogService.updateProfessional(collabAuthId, organization.id(), collabProf.getId(), new UpdateProfessionalRequest(null, true));

        assertTrue(professionalRepository.findById(collabProf.getId()).orElseThrow().isActive());

        // 5. Emptying the schedule automatically deactivates active professional
        workingHoursService.updateWorkingHours(collabAuthId, organization.id(), collabProf.getId(), new UpdateWorkingHoursRequest(List.of()));

        ProfessionalEntity refreshedProf = professionalRepository.findById(collabProf.getId()).orElseThrow();
        assertFalse(refreshedProf.isActive(), "Professional must be automatically deactivated when schedule is emptied");
        assertEquals(0, workingHourRepository.countByProfessionalId(collabProf.getId()));
    }

    @Test
    @DisplayName("Configuring working hours on inactive professional does NOT automatically reactivate them")
    void shouldNotAutomaticallyReactivateWhenHoursConfigured() {
        // Inactive professional
        assertFalse(collabProf.isActive());

        // Configure valid working hours
        workingHoursService.updateWorkingHours(
                collabAuthId, organization.id(), collabProf.getId(),
                new UpdateWorkingHoursRequest(List.of(new WorkingHourIntervalDto(1, LocalTime.of(9, 0), LocalTime.of(18, 0))))
        );

        // Still inactive!
        ProfessionalEntity refreshedProf = professionalRepository.findById(collabProf.getId()).orElseThrow();
        assertFalse(refreshedProf.isActive(), "Adding hours must never reactivate professional automatically");
    }

    @Test
    @DisplayName("Authorization: COLLABORATOR cannot manage another professional's schedule")
    void shouldEnforceAuthorizationOnWorkingHours() {
        // Collab cannot update Owner's working hours
        assertThrows(NotOrganizationMemberException.class, () ->
                workingHoursService.updateWorkingHours(
                        collabAuthId, organization.id(), ownerProf.getId(),
                        new UpdateWorkingHoursRequest(List.of())
                )
        );

        // OWNER can update Collab's working hours
        WorkingHourResponse response = workingHoursService.updateWorkingHours(
                ownerAuthId, organization.id(), collabProf.getId(),
                new UpdateWorkingHoursRequest(List.of(new WorkingHourIntervalDto(3, LocalTime.of(10, 0), LocalTime.of(19, 0))))
        );
        assertEquals(1, response.intervals().size());
    }

    @Test
    @DisplayName("Concurrent working hours updates on same professional: serialized under pessimistic lock")
    void shouldSerializeConcurrentWorkingHoursUpdates() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);

        List<WorkingHourIntervalDto> setA = List.of(
                new WorkingHourIntervalDto(1, LocalTime.of(9, 0), LocalTime.of(17, 0))
        );
        List<WorkingHourIntervalDto> setB = List.of(
                new WorkingHourIntervalDto(2, LocalTime.of(10, 0), LocalTime.of(18, 0)),
                new WorkingHourIntervalDto(3, LocalTime.of(10, 0), LocalTime.of(18, 0))
        );

        Callable<WorkingHourResponse> taskA = () ->
                workingHoursService.updateWorkingHours(ownerAuthId, organization.id(), collabProf.getId(), new UpdateWorkingHoursRequest(setA));
        Callable<WorkingHourResponse> taskB = () ->
                workingHoursService.updateWorkingHours(ownerAuthId, organization.id(), collabProf.getId(), new UpdateWorkingHoursRequest(setB));

        List<Future<WorkingHourResponse>> futures = executor.invokeAll(List.of(taskA, taskB));
        executor.shutdown();

        WorkingHourResponse rA = futures.get(0).get();
        WorkingHourResponse rB = futures.get(1).get();

        assertNotNull(rA);
        assertNotNull(rB);

        long finalCount = workingHourRepository.countByProfessionalId(collabProf.getId());
        assertTrue(finalCount == 1 || finalCount == 2, "Final schedule count must correspond to setA or setB atomically");
    }
}
