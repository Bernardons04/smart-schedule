package com.smartschedule.backend.organization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import com.smartschedule.backend.organization.service.OrganizationService;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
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
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@ActiveProfiles("local")
class OrganizationPostgresIntegrationTest {

    private static final String PG_URL = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String APP_USER = "smartschedule_app";
    private static final String APP_PASS = "postgres";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> PG_URL);
        registry.add("spring.datasource.username", () -> APP_USER);
        registry.add("spring.datasource.password", () -> APP_PASS);
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.user", () -> FLYWAY_USER);
        registry.add("spring.flyway.password", () -> FLYWAY_PASS);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private OrganizationService organizationService;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private ProfessionalRepository professionalRepository;

    @Autowired
    private com.smartschedule.backend.catalog.repository.ServiceRepository serviceRepository;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanUp() {
        serviceRepository.deleteAll();
        professionalRepository.deleteAll();
        membershipRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Verify Migration V3 applies organizations, members and professionals tables")
    void shouldVerifyV3MigrationApplied() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt = conn.createStatement()) {

            ResultSet rsFlyway = stmt.executeQuery("SELECT version, success FROM flyway_schema_history ORDER BY installed_rank");
            List<String> versions = new ArrayList<>();
            while (rsFlyway.next()) {
                assertTrue(rsFlyway.getBoolean("success"));
                versions.add(rsFlyway.getString("version"));
            }
            assertTrue(versions.contains("3"), "Migration V3 must be applied");

            ResultSet rsRls = stmt.executeQuery("SELECT relname FROM pg_class WHERE relname IN ('organizations', 'organization_members', 'professionals') AND relrowsecurity = true");
            int rlsCount = 0;
            while (rsRls.next()) {
                rlsCount++;
            }
            assertEquals(3, rlsCount, "All 3 tables must have RLS enabled");
        }
    }

    @Test
    @DisplayName("Create organization atomic owner membership and professional profile")
    void shouldCreateOrganizationAtomically() {
        UUID authId = UUID.randomUUID();
        UserEntity user = new UserEntity(UUID.randomUUID(), authId, "owner@integration.com", "Owner Name", null, null, Instant.now(), Instant.now());
        userRepository.save(user);

        CreateOrganizationRequest request = new CreateOrganizationRequest("Studio Beleza", null, null, "Rua Central, 100", "+5511999998888", 3);
        OrganizationResponse response = organizationService.createOrganization(authId, request);

        assertNotNull(response.id());
        assertEquals("studio-beleza", response.slug());
        assertEquals(MemberRole.OWNER, response.role());

        // Verify database state
        assertTrue(organizationRepository.existsById(response.id()));
        assertTrue(membershipRepository.findActiveMembership(response.id(), user.getId()).isPresent());
        assertTrue(professionalRepository.findByOrganizationIdAndUserId(response.id(), user.getId()).isPresent());
    }

    @Test
    @DisplayName("Concurrent organization creation handles slug collision with retry")
    void shouldHandleConcurrentSlugCollision() throws Exception {
        UUID authId1 = UUID.randomUUID();
        UUID authId2 = UUID.randomUUID();

        UserEntity u1 = userRepository.save(new UserEntity(UUID.randomUUID(), authId1, "u1@slug.com", "U1", null, null, Instant.now(), Instant.now()));
        UserEntity u2 = userRepository.save(new UserEntity(UUID.randomUUID(), authId2, "u2@slug.com", "U2", null, null, Instant.now(), Instant.now()));

        CreateOrganizationRequest request = new CreateOrganizationRequest("Barbearia Elegance", null, null, null, null, 2);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<OrganizationResponse> task1 = () -> organizationService.createOrganization(authId1, request);
        Callable<OrganizationResponse> task2 = () -> organizationService.createOrganization(authId2, request);

        List<Future<OrganizationResponse>> futures = executor.invokeAll(List.of(task1, task2));
        executor.shutdown();

        OrganizationResponse r1 = futures.get(0).get();
        OrganizationResponse r2 = futures.get(1).get();

        assertNotNull(r1);
        assertNotNull(r2);
        assertFalse(r1.slug().equals(r2.slug()), "Both organizations must receive distinct slugs");
        assertTrue(r1.slug().startsWith("barbearia-elegance") && r2.slug().startsWith("barbearia-elegance"));
    }

    @Test
    @DisplayName("Multi-tenant isolation: non-member cannot access organization")
    void shouldEnforceMultiTenantIsolation() {
        UUID ownerAuth = UUID.randomUUID();
        UUID outsiderAuth = UUID.randomUUID();

        userRepository.save(new UserEntity(UUID.randomUUID(), ownerAuth, "owner@tenant.com", "Owner", null, null, Instant.now(), Instant.now()));
        userRepository.save(new UserEntity(UUID.randomUUID(), outsiderAuth, "outsider@tenant.com", "Outsider", null, null, Instant.now(), Instant.now()));

        OrganizationResponse org = organizationService.createOrganization(ownerAuth, new CreateOrganizationRequest("Private Clinic", null, null, null, null, 2));

        assertThrows(NotOrganizationMemberException.class, () -> organizationService.getOrganization(outsiderAuth, org.id()));
    }

    @Test
    @DisplayName("Pre-register collaborator by email creates user, membership and professional")
    void shouldInviteCollaborator() {
        UUID ownerAuth = UUID.randomUUID();
        UserEntity owner = userRepository.save(new UserEntity(UUID.randomUUID(), ownerAuth, "boss@company.com", "Boss", null, null, Instant.now(), Instant.now()));

        OrganizationResponse org = organizationService.createOrganization(ownerAuth, new CreateOrganizationRequest("Consultoria", null, null, null, null, 2));

        MemberResponse member = organizationService.inviteMember(ownerAuth, org.id(), new InviteMemberRequest("novo_colaborador@company.com"));

        assertNotNull(member.userId());
        assertEquals("novo_colaborador@company.com", member.email());
        assertEquals(MemberRole.COLLABORATOR, member.role());
        assertTrue(member.isActive());

        // Check professional profile created
        assertTrue(professionalRepository.findByOrganizationIdAndUserId(org.id(), member.userId()).isPresent());
    }

    @Test
    @DisplayName("Concurrent deactivation of last owners: lock on organization prevents leaving 0 owners")
    void shouldPreventLeavingZeroOwnersUnderConcurrency() throws Exception {
        UUID auth1 = UUID.randomUUID();
        UUID auth2 = UUID.randomUUID();

        UserEntity o1 = userRepository.save(new UserEntity(UUID.randomUUID(), auth1, "o1@own.com", "Owner 1", null, null, Instant.now(), Instant.now()));
        UserEntity o2 = userRepository.save(new UserEntity(UUID.randomUUID(), auth2, "o2@own.com", "Owner 2", null, null, Instant.now(), Instant.now()));

        OrganizationResponse org = organizationService.createOrganization(auth1, new CreateOrganizationRequest("Double Owner", null, null, null, null, 2));

        // Add second owner
        membershipRepository.save(new MembershipEntity(new MembershipId(org.id(), o2.getId()), MemberRole.OWNER, true, Instant.now()));
        professionalRepository.save(new ProfessionalEntity(UUID.randomUUID(), org.id(), o2.getId(), null, false, Instant.now(), Instant.now()));

        // Both owners attempt to deactivate each other simultaneously
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<Boolean> task1 = () -> {
            try {
                organizationService.deactivateMember(auth1, org.id(), o2.getId());
                return true;
            } catch (BusinessRuleException | NotOrganizationMemberException ex) {
                return false;
            }
        };
        Callable<Boolean> task2 = () -> {
            try {
                organizationService.deactivateMember(auth2, org.id(), o1.getId());
                return true;
            } catch (BusinessRuleException | NotOrganizationMemberException ex) {
                return false;
            }
        };

        List<Future<Boolean>> futures = executor.invokeAll(List.of(task1, task2));
        executor.shutdown();

        boolean res1 = futures.get(0).get();
        boolean res2 = futures.get(1).get();

        // Exactly one should succeed, the other must fail with BusinessRuleException
        assertTrue((res1 && !res2) || (!res1 && res2), "Exactly one deactivation must succeed to preserve at least 1 active owner");

        long activeOwners = membershipRepository.countByOrganizationIdAndRoleAndIsActiveTrue(org.id(), MemberRole.OWNER);
        assertEquals(1L, activeOwners, "Organization must still have exactly 1 active OWNER");
    }
}
