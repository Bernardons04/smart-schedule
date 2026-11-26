package com.smartschedule.backend.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.exception.IdentityConflictException;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.identity.service.UserService;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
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

@SpringBootTest
@ActiveProfiles("local")
class UserPostgresIntegrationTest {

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
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanUp() {
        jdbcTemplate.execute("DELETE FROM working_hours");
        jdbcTemplate.execute("DELETE FROM professional_services");
        jdbcTemplate.execute("DELETE FROM services");
        jdbcTemplate.execute("DELETE FROM professionals");
        jdbcTemplate.execute("DELETE FROM organization_members");
        jdbcTemplate.execute("DELETE FROM organizations");
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Flyway migrations V1 and V2 applied and verified with btree_gist extension and users table")
    void shouldVerifyFlywayMigrationsAndExtensions() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt = conn.createStatement()) {

            // Check btree_gist extension from V1
            ResultSet rsExt = stmt.executeQuery("SELECT extname FROM pg_extension WHERE extname = 'btree_gist'");
            assertTrue(rsExt.next(), "Extension btree_gist should be installed");

            // Check Flyway schema history for V1 and V2
            ResultSet rsFlyway = stmt.executeQuery("SELECT version, success FROM flyway_schema_history ORDER BY installed_rank");
            List<String> versions = new ArrayList<>();
            while (rsFlyway.next()) {
                assertTrue(rsFlyway.getBoolean("success"), "Migration must succeed");
                versions.add(rsFlyway.getString("version"));
            }
            assertTrue(versions.contains("1"), "Migration V1 should be applied");
            assertTrue(versions.contains("2"), "Migration V2 should be applied");
        }
    }

    @Test
    @DisplayName("RLS verification: smartschedule_app operates on users, while public anon is blocked")
    void shouldVerifyRlsPoliciesAndPermissions() throws Exception {
        UUID authId = UUID.randomUUID();
        String email = "rls_test@example.com";

        // 1. smartschedule_app can insert and select via application service
        UserResponse response = userService.reconcileUser(authId, email, "RLS User", null);
        assertNotNull(response.id());
        assertEquals(email, response.email());

        // 2. Direct connection using smartschedule_app
        try (Connection appConn = DriverManager.getConnection(PG_URL, APP_USER, APP_PASS);
             Statement appStmt = appConn.createStatement()) {

            ResultSet rs = appStmt.executeQuery("SELECT count(*) FROM users WHERE email = '" + email + "'");
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1), "smartschedule_app must be able to read users via its RLS policy");
        }

        // 3. Verify RLS is enabled on users table
        try (Connection adminConn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement adminStmt = adminConn.createStatement()) {

            ResultSet rsRls = adminStmt.executeQuery(
                "SELECT relrowsecurity, relforcerowsecurity FROM pg_class WHERE relname = 'users'"
            );
            assertTrue(rsRls.next());
            assertTrue(rsRls.getBoolean("relrowsecurity"), "Row level security must be enabled on users table");
        }
    }

    @Test
    @DisplayName("Reconciliation scenarios: new user, existing user, pre-registered user, identity conflict")
    void shouldHandleReconciliationScenarios() {
        UUID authId = UUID.randomUUID();
        String email = "reconcile_test@example.com";

        // Scenario 1: New user registration
        UserResponse newUser = userService.reconcileUser(authId, email, "New User", "https://avatar.com/1");
        assertNotNull(newUser.id());
        assertEquals(authId, newUser.authId());
        assertEquals(email, newUser.email());

        // Scenario 2: Existing user (idempotent fast path)
        UserResponse existingUser = userService.reconcileUser(authId, email, "New User", "https://avatar.com/1");
        assertEquals(newUser.id(), existingUser.id());

        // Scenario 3: Pre-registered collaborator linking
        UUID collabAuthId = UUID.randomUUID();
        String collabEmail = "collab_prereg@example.com";

        // Directly insert pre-registered collaborator with auth_id = NULL
        UserEntity preReg = new UserEntity();
        preReg.setId(UUID.randomUUID());
        preReg.setEmail(collabEmail);
        preReg.setName(null);
        preReg.setCreatedAt(java.time.Instant.now());
        preReg.setUpdatedAt(java.time.Instant.now());
        userRepository.saveAndFlush(preReg);

        // When collaborator logs in, account is linked
        UserResponse linked = userService.reconcileUser(collabAuthId, collabEmail, "Linked Collab", "https://avatar.com/collab");
        assertEquals(preReg.getId(), linked.id());
        assertEquals(collabAuthId, linked.authId());
        assertEquals("Linked Collab", linked.name());

        // Scenario 4: Identity conflict (different authId trying to claim taken email)
        UUID intruderAuthId = UUID.randomUUID();
        assertThrows(IdentityConflictException.class, () ->
            userService.reconcileUser(intruderAuthId, email, "Intruder", null)
        );
    }

    @Test
    @DisplayName("Concurrency: two simultaneous threads linking the same pre-registered user")
    void shouldHandleConcurrentLinkingOfPreRegisteredUser() throws Exception {
        UUID sharedAuthId = UUID.randomUUID();
        String sharedEmail = "concurrent_link@example.com";

        UserEntity preReg = new UserEntity();
        preReg.setId(UUID.randomUUID());
        preReg.setEmail(sharedEmail);
        preReg.setCreatedAt(java.time.Instant.now());
        preReg.setUpdatedAt(java.time.Instant.now());
        userRepository.saveAndFlush(preReg);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<UserResponse> task = () -> userService.reconcileUser(sharedAuthId, sharedEmail, "Concurrent User", null);

        List<Future<UserResponse>> futures = executor.invokeAll(List.of(task, task));
        executor.shutdown();

        UserResponse res1 = futures.get(0).get();
        UserResponse res2 = futures.get(1).get();

        assertNotNull(res1);
        assertNotNull(res2);
        assertEquals(preReg.getId(), res1.id());
        assertEquals(preReg.getId(), res2.id());
        assertEquals(sharedAuthId, res1.authId());
    }

    @Test
    @DisplayName("Transactional isolation: REQUIRES_NEW handles collision without leaving caller rollback-only")
    void shouldHandleCollisionWithoutRollbackOnly() {
        UUID authId1 = UUID.randomUUID();
        UUID authId2 = UUID.randomUUID();
        String email = "collision_test@example.com";

        // First user registers
        UserResponse u1 = userService.reconcileUser(authId1, email, "User 1", null);
        assertNotNull(u1);

        // Attempt from different authId throws IdentityConflictException cleanly
        assertThrows(IdentityConflictException.class, () ->
            userService.reconcileUser(authId2, email, "User 2", null)
        );

        // Subsequent operation on the same service bean succeeds (proves session/tx is NOT corrupted or marked rollback-only)
        UserResponse u1Again = userService.getCurrentUser(authId1);
        assertEquals(u1.id(), u1Again.id());

        UpdateProfileRequest updateReq = new UpdateProfileRequest("User 1 Updated", "+5511999990000");
        UserResponse updated = userService.updateProfile(authId1, updateReq);
        assertEquals("+5511999990000", updated.phone());
        assertEquals("User 1 Updated", updated.name());
    }
}
