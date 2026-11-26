package com.smartschedule.backend.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Integration tests for Migration V4 (services, professional_services, working_hours).
 * Exercises DDL constraints, composite FK multi-tenant integrity, RLS and grants.
 * Uses real PostgreSQL 17 on port 5433.
 */
@SpringBootTest
@ActiveProfiles("local")
class MigrationV4PostgresTest {

    private static final String PG_URL     = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String APP_USER   = "smartschedule_app";
    private static final String APP_PASS   = "postgres";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",             () -> PG_URL);
        registry.add("spring.datasource.username",        () -> APP_USER);
        registry.add("spring.datasource.password",        () -> APP_PASS);
        registry.add("spring.flyway.enabled",             () -> "true");
        registry.add("spring.flyway.user",                () -> FLYWAY_USER);
        registry.add("spring.flyway.password",            () -> FLYWAY_PASS);
        registry.add("spring.jpa.hibernate.ddl-auto",    () -> "validate");
    }

    // IDs created in each test – cleaned up in @AfterEach
    private UUID orgId;
    private UUID userId;
    private UUID profId;

    @BeforeEach
    void setUp() throws Exception {
        orgId  = UUID.randomUUID();
        userId = UUID.randomUUID();
        profId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            // Insert prerequisite user
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, created_at, updated_at)
                VALUES ('%s', '%s', 'v4test@example.com', 'V4 Tester', NOW(), NOW())
                """.formatted(userId, UUID.randomUUID()));

            // Insert prerequisite organization
            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'V4 Test Org', 'v4-test-org', 2, NOW(), NOW())
                """.formatted(orgId));

            // Insert prerequisite membership
            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgId, userId));

            // Insert prerequisite professional (required for professional_services and working_hours FKs)
            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', false, NOW(), NOW())
                """.formatted(profId, orgId, userId));
        }
    }

    @AfterEach
    void cleanUp() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("DELETE FROM working_hours");
            stmt.execute("DELETE FROM professional_services");
            stmt.execute("DELETE FROM services");
            stmt.execute("DELETE FROM professionals");
            stmt.execute("DELETE FROM organization_members");
            stmt.execute("DELETE FROM organizations");
            stmt.execute("DELETE FROM users WHERE email = 'v4test@example.com'");
            stmt.execute("DELETE FROM users WHERE email = 'v4test-org2@example.com'");
        }
    }

    // ─── 1. Migration Applied ────────────────────────────────────────────────

    @Test
    @DisplayName("Migration V4 is applied successfully and all 4 versions exist")
    void shouldVerifyV4MigrationApplied() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            ResultSet rs = stmt.executeQuery(
                "SELECT version, success FROM flyway_schema_history ORDER BY installed_rank");
            List<String> versions = new ArrayList<>();
            while (rs.next()) {
                assertTrue(rs.getBoolean("success"),
                    "Every applied migration must be successful");
                versions.add(rs.getString("version"));
            }
            assertTrue(versions.contains("4"), "Migration V4 must be applied");
        }
    }

    @Test
    @DisplayName("V4 tables have RLS enabled")
    void shouldHaveRlsEnabledOnV4Tables() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            ResultSet rs = stmt.executeQuery("""
                SELECT relname FROM pg_class
                WHERE relname IN ('services', 'professional_services', 'working_hours')
                  AND relrowsecurity = true
                """);
            int count = 0;
            while (rs.next()) count++;
            assertEquals(3, count, "All 3 V4 tables must have RLS enabled");
        }
    }

    @Test
    @DisplayName("smartschedule_app role has DML grants on V4 tables")
    void shouldHaveDmlGrantsForAppRole() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            ResultSet rs = stmt.executeQuery("""
                SELECT table_name, privilege_type
                FROM information_schema.role_table_grants
                WHERE grantee = 'smartschedule_app'
                  AND table_name IN ('services', 'professional_services', 'working_hours')
                  AND privilege_type IN ('SELECT','INSERT','UPDATE','DELETE')
                """);
            int count = 0;
            while (rs.next()) count++;
            // 3 tables × 4 privileges = 12
            assertEquals(12, count,
                "smartschedule_app must have SELECT, INSERT, UPDATE, DELETE on each V4 table");
        }
    }

    // ─── 2. services Constraints ─────────────────────────────────────────────

    @Test
    @DisplayName("chk_services_duration rejects non-multiple-of-5 duration")
    void shouldRejectDurationNotMultipleOf5() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            UUID svcId = UUID.randomUUID();
            var ex = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO services (id, organization_id, name, price_cents, currency,
                                         duration_minutes, created_at, updated_at)
                    VALUES ('%s', '%s', 'Bad Duration Svc', 1000, 'BRL', 12, NOW(), NOW())
                    """.formatted(svcId, orgId)));
            assertTrue(ex.getMessage().contains("chk_services_duration"),
                "Must violate chk_services_duration for 12 min");
        }
    }

    @Test
    @DisplayName("chk_services_duration accepts valid multiple-of-5 duration")
    void shouldAcceptDurationMultipleOf5() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            UUID svcId = UUID.randomUUID();
            // 15 min is a valid multiple of 5
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency,
                                     duration_minutes, created_at, updated_at)
                VALUES ('%s', '%s', 'Good Duration Svc', 500, 'BRL', 15, NOW(), NOW())
                """.formatted(svcId, orgId));

            ResultSet rs = stmt.executeQuery(
                "SELECT id FROM services WHERE id = '%s'".formatted(svcId));
            assertTrue(rs.next(), "Service with 15-min duration must be persisted");
        }
    }

    @Test
    @DisplayName("chk_services_price rejects negative price")
    void shouldRejectNegativePrice() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            UUID svcId = UUID.randomUUID();
            var ex = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO services (id, organization_id, name, price_cents, currency,
                                         duration_minutes, created_at, updated_at)
                    VALUES ('%s', '%s', 'Neg Price Svc', -1, 'BRL', 30, NOW(), NOW())
                    """.formatted(svcId, orgId)));
            assertTrue(ex.getMessage().contains("chk_services_price"),
                "Must violate chk_services_price for negative price");
        }
    }

    @Test
    @DisplayName("chk_services_price accepts zero price (free service)")
    void shouldAcceptZeroPrice() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            UUID svcId = UUID.randomUUID();
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency,
                                     duration_minutes, created_at, updated_at)
                VALUES ('%s', '%s', 'Free Svc', 0, 'BRL', 30, NOW(), NOW())
                """.formatted(svcId, orgId));

            ResultSet rs = stmt.executeQuery(
                "SELECT id FROM services WHERE id = '%s'".formatted(svcId));
            assertTrue(rs.next(), "Free service (price_cents=0) must be persisted");
        }
    }

    @Test
    @DisplayName("chk_services_currency rejects non-BRL currency")
    void shouldRejectNonBrlCurrency() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            UUID svcId = UUID.randomUUID();
            var ex = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO services (id, organization_id, name, price_cents, currency,
                                         duration_minutes, created_at, updated_at)
                    VALUES ('%s', '%s', 'USD Svc', 1000, 'USD', 30, NOW(), NOW())
                    """.formatted(svcId, orgId)));
            assertTrue(ex.getMessage().contains("chk_services_currency"),
                "Must violate chk_services_currency for 'USD'");
        }
    }

    // ─── 3. working_hours Constraints ────────────────────────────────────────

    @Test
    @DisplayName("chk_working_hours_day rejects day_of_week outside 1-7")
    void shouldRejectInvalidDayOfWeek() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            var ex = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', 8, '09:00', '17:00', NOW())
                    """.formatted(UUID.randomUUID(), profId)));
            assertTrue(ex.getMessage().contains("chk_working_hours_day"),
                "Must violate chk_working_hours_day for day=8");
        }
    }

    @Test
    @DisplayName("chk_working_hours_time rejects start_time >= end_time")
    void shouldRejectStartTimeNotBeforeEndTime() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            // start == end
            var ex1 = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', 1, '09:00', '09:00', NOW())
                    """.formatted(UUID.randomUUID(), profId)));
            assertTrue(ex1.getMessage().contains("chk_working_hours_time"),
                "Must violate chk_working_hours_time when start == end");

            // start > end
            var ex2 = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', 1, '18:00', '09:00', NOW())
                    """.formatted(UUID.randomUUID(), profId)));
            assertTrue(ex2.getMessage().contains("chk_working_hours_time"),
                "Must violate chk_working_hours_time when start > end");
        }
    }

    @Test
    @DisplayName("Adjacent intervals [09:00-12:00] and [12:00-18:00] on same day are accepted")
    void shouldAcceptAdjacentIntervals() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                VALUES ('%s', '%s', 1, '09:00', '12:00', NOW())
                """.formatted(UUID.randomUUID(), profId));

            stmt.execute("""
                INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                VALUES ('%s', '%s', 1, '12:00', '18:00', NOW())
                """.formatted(UUID.randomUUID(), profId));

            ResultSet rs = stmt.executeQuery(
                "SELECT COUNT(*) FROM working_hours WHERE professional_id = '%s'".formatted(profId));
            rs.next();
            assertEquals(2, rs.getInt(1), "Both adjacent intervals must be persisted");
        }
    }

    // ─── 4. Multi-tenant FK Composite Integrity ──────────────────────────────

    @Test
    @DisplayName("professional_services rejects cross-tenant association (professional org A, service org B)")
    void shouldRejectCrossTenantAssociation() throws Exception {
        // Create a second, isolated organization and service in it
        UUID orgBId   = UUID.randomUUID();
        UUID userBId  = UUID.randomUUID();
        UUID svcBId   = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, created_at, updated_at)
                VALUES ('%s', '%s', 'v4test-org2@example.com', 'Org B User', NOW(), NOW())
                """.formatted(userBId, UUID.randomUUID()));

            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'V4 Org B', 'v4-org-b', 2, NOW(), NOW())
                """.formatted(orgBId));

            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgBId, userBId));

            // Service belongs to Org B
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency,
                                     duration_minutes, created_at, updated_at)
                VALUES ('%s', '%s', 'Org B Service', 1000, 'BRL', 30, NOW(), NOW())
                """.formatted(svcBId, orgBId));

            // Professional profId belongs to Org A — trying to associate with svcBId (Org B):
            // The composite FK requires (service_id, organization_id) in services, but
            // professional's org A ≠ service's org B → FK violation expected.
            var ex = org.junit.jupiter.api.Assertions.assertThrows(SQLException.class, () ->
                stmt.execute("""
                    INSERT INTO professional_services (professional_id, service_id, organization_id, created_at)
                    VALUES ('%s', '%s', '%s', NOW())
                    """.formatted(profId, svcBId, orgId)));  // orgId = Org A
            assertTrue(
                ex.getMessage().contains("fk_prof_services_service")
                || ex.getSQLState().startsWith("23"),  // FK violation SQL state
                "Must violate FK when service belongs to a different organization");

            // Cleanup org B data (AfterEach only deletes by email and common tables)
            stmt.execute("DELETE FROM services WHERE organization_id = '%s'".formatted(orgBId));
            stmt.execute("DELETE FROM organization_members WHERE organization_id = '%s'".formatted(orgBId));
            stmt.execute("DELETE FROM organizations WHERE id = '%s'".formatted(orgBId));
        }
    }

    @Test
    @DisplayName("professional_services accepts same-tenant professional and service association")
    void shouldAcceptSameTenantAssociation() throws Exception {
        UUID svcId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency,
                                     duration_minutes, created_at, updated_at)
                VALUES ('%s', '%s', 'Valid Service', 1500, 'BRL', 60, NOW(), NOW())
                """.formatted(svcId, orgId));

            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id, created_at)
                VALUES ('%s', '%s', '%s', NOW())
                """.formatted(profId, svcId, orgId));

            ResultSet rs = stmt.executeQuery("""
                SELECT COUNT(*) FROM professional_services
                WHERE professional_id = '%s' AND service_id = '%s'
                """.formatted(profId, svcId));
            rs.next();
            assertEquals(1, rs.getInt(1), "Same-tenant association must be persisted");
        }
    }

    // ─── 5. RLS: smartschedule_app can DML via its own connection ────────────

    @Test
    @DisplayName("smartschedule_app role can insert and select services under RLS")
    void shouldAllowAppRoleDmlOnServicesUnderRls() throws Exception {
        UUID svcId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, APP_USER, APP_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency,
                                     duration_minutes, created_at, updated_at)
                VALUES ('%s', '%s', 'App Role Svc', 2000, 'BRL', 45, NOW(), NOW())
                """.formatted(svcId, orgId));

            ResultSet rs = stmt.executeQuery(
                "SELECT id FROM services WHERE id = '%s'".formatted(svcId));
            assertTrue(rs.next(),
                "smartschedule_app must be able to SELECT its own inserted service under RLS");
        }
    }

    @Test
    @DisplayName("smartschedule_app role can insert and select working_hours under RLS")
    void shouldAllowAppRoleDmlOnWorkingHoursUnderRls() throws Exception {
        UUID whId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, APP_USER, APP_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                VALUES ('%s', '%s', 2, '10:00', '18:00', NOW())
                """.formatted(whId, profId));

            ResultSet rs = stmt.executeQuery(
                "SELECT id FROM working_hours WHERE id = '%s'".formatted(whId));
            assertTrue(rs.next(),
                "smartschedule_app must be able to SELECT its own inserted working_hour under RLS");
        }
    }
}
