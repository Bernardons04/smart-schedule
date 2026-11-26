package com.smartschedule.backend.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Integration tests for Migration V5 (time_off, bookings).
 * Exercises Flyway migration, Hibernate validation, GiST exclusion constraint,
 * composite foreign keys, check constraints, RLS policies, and Spring Data Repositories.
 * Uses real PostgreSQL 17 on port 5433.
 */
@SpringBootTest
@ActiveProfiles("local")
class MigrationV5PostgresTest {

    private static final String PG_URL      = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String APP_USER    = "smartschedule_app";
    private static final String APP_PASS    = "postgres";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",          () -> PG_URL);
        registry.add("spring.datasource.username",     () -> APP_USER);
        registry.add("spring.datasource.password",     () -> APP_PASS);
        registry.add("spring.flyway.enabled",          () -> "true");
        registry.add("spring.flyway.user",             () -> FLYWAY_USER);
        registry.add("spring.flyway.password",         () -> FLYWAY_PASS);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private TimeOffRepository timeOffRepository;

    private UUID orgId;
    private UUID orgId2;
    private UUID customerId;
    private UUID professionalUserId;
    private UUID profId;
    private UUID serviceId;

    @BeforeEach
    void setUp() throws Exception {
        orgId              = UUID.randomUUID();
        orgId2             = UUID.randomUUID();
        customerId         = UUID.randomUUID();
        professionalUserId = UUID.randomUUID();
        profId             = UUID.randomUUID();
        serviceId          = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            // 1. Users: Customer and Professional
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, created_at, updated_at)
                VALUES ('%s', '%s', 'customer-%s@example.com', 'Customer User', NOW(), NOW())
                """.formatted(customerId, UUID.randomUUID(), customerId));

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, created_at, updated_at)
                VALUES ('%s', '%s', 'prof-%s@example.com', 'Prof User', NOW(), NOW())
                """.formatted(professionalUserId, UUID.randomUUID(), professionalUserId));

            // 2. Organizations
            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'V5 Test Org', 'v5-test-org-%s', 2, NOW(), NOW())
                """.formatted(orgId, orgId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'V5 Test Org 2', 'v5-test-org2-%s', 2, NOW(), NOW())
                """.formatted(orgId2, orgId2.toString().substring(0, 8)));

            // 3. Organization Members
            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'COLLABORATOR', true, NOW())
                """.formatted(orgId, professionalUserId));

            // 4. Professionals
            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', true, NOW(), NOW())
                """.formatted(profId, orgId, professionalUserId));

            // 5. Services
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Corte de Cabelo', 5000, 30, true, NOW(), NOW())
                """.formatted(serviceId, orgId));

            // 6. Professional Service Association
            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, serviceId, orgId));
        }
    }

    @AfterEach
    void cleanUp() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("DELETE FROM bookings");
            stmt.execute("DELETE FROM time_off");
            stmt.execute("DELETE FROM professional_services");
            stmt.execute("DELETE FROM services");
            stmt.execute("DELETE FROM professionals");
            stmt.execute("DELETE FROM organization_members");
            stmt.execute("DELETE FROM organizations WHERE id IN ('%s', '%s')".formatted(orgId, orgId2));
            stmt.execute("DELETE FROM users WHERE id IN ('%s', '%s')".formatted(customerId, professionalUserId));
        }
    }

    @Nested
    @DisplayName("1. Flyway & Schema Validation")
    class FlywayAndSchemaTests {

        @Test
        @DisplayName("Migration V5 was applied and recorded in flyway_schema_history")
        void migrationV5IsRecorded() throws Exception {
            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
                 PreparedStatement stmt = conn.prepareStatement(
                     "SELECT success FROM flyway_schema_history WHERE version = '5'")) {
                ResultSet rs = stmt.executeQuery();
                assertTrue(rs.next(), "V5 migration must exist in flyway_schema_history");
                assertTrue(rs.getBoolean("success"), "V5 migration must have succeeded");
            }
        }

        @Test
        @DisplayName("Repositories injected and Hibernate validate passed without errors")
        void contextLoadsAndRepositoriesAvailable() {
            assertNotNull(bookingRepository);
            assertNotNull(timeOffRepository);
        }
    }

    @Nested
    @DisplayName("2. GiST Exclusion Constraint & Overlapping")
    class GistExclusionConstraintTests {

        @Test
        @DisplayName("Throws SQLState 23P01 on overlapping CONFIRMED bookings for same professional")
        void overlappingConfirmedBookingsThrows23P01() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T10:30:00Z");
            Instant t3 = Instant.parse("2026-12-01T11:00:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS)) {
                // First booking: [10:00, 10:30)
                try (PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                          start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                          duration_minutes_snapshot, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)) {
                    stmt.setObject(1, UUID.randomUUID());
                    stmt.setObject(2, orgId);
                    stmt.setObject(3, profId);
                    stmt.setObject(4, serviceId);
                    stmt.setObject(5, customerId);
                    stmt.setObject(6, java.sql.Timestamp.from(t1));
                    stmt.setObject(7, java.sql.Timestamp.from(t2));
                    stmt.setInt(8, 5000);
                    stmt.setString(9, "Corte");
                    stmt.setInt(10, 30);
                    stmt.setString(11, "CONFIRMED");
                    stmt.executeUpdate();
                }

                // Second booking overlapping: [10:15, 10:45)
                Instant overlapStart = Instant.parse("2026-12-01T10:15:00Z");
                Instant overlapEnd   = Instant.parse("2026-12-01T10:45:00Z");

                try (PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                          start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                          duration_minutes_snapshot, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                    """)) {
                    stmt.setObject(1, UUID.randomUUID());
                    stmt.setObject(2, orgId);
                    stmt.setObject(3, profId);
                    stmt.setObject(4, serviceId);
                    stmt.setObject(5, customerId);
                    stmt.setObject(6, java.sql.Timestamp.from(overlapStart));
                    stmt.setObject(7, java.sql.Timestamp.from(overlapEnd));
                    stmt.setInt(8, 5000);
                    stmt.setString(9, "Corte");
                    stmt.setInt(10, 30);
                    stmt.setString(11, "CONFIRMED");

                    SQLException ex = assertThrows(SQLException.class, stmt::executeUpdate);
                    assertEquals("23P01", ex.getSQLState(), "Expected exclusion_violation (23P01)");
                }
            }
        }

        @Test
        @DisplayName("Adjacent bookings [10:00, 10:30) and [10:30, 11:00) succeed without exclusion error")
        void adjacentBookingsSucceed() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T10:30:00Z");
            Instant t3 = Instant.parse("2026-12-01T11:00:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS)) {
                // Booking 1: [10:00, 10:30)
                insertBooking(conn, UUID.randomUUID(), t1, t2, "CONFIRMED");
                // Booking 2: [10:30, 11:00)
                insertBooking(conn, UUID.randomUUID(), t2, t3, "CONFIRMED");
            }
        }

        @Test
        @DisplayName("CANCELED booking does not prevent new CONFIRMED booking in same slot")
        void canceledBookingDoesNotConflict() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T14:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T14:30:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS)) {
                // Booking 1: [14:00, 14:30) CANCELED
                insertBooking(conn, UUID.randomUUID(), t1, t2, "CANCELED");
                // Booking 2: [14:00, 14:30) CONFIRMED -> Should succeed!
                insertBooking(conn, UUID.randomUUID(), t1, t2, "CONFIRMED");
            }
        }

        @Test
        @DisplayName("NO_SHOW booking blocks new CONFIRMED booking in same slot")
        void noShowBookingBlocksNewBooking() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T16:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T16:30:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS)) {
                insertBooking(conn, UUID.randomUUID(), t1, t2, "NO_SHOW");

                SQLException ex = assertThrows(SQLException.class, () ->
                    insertBooking(conn, UUID.randomUUID(), t1, t2, "CONFIRMED")
                );
                assertEquals("23P01", ex.getSQLState());
            }
        }

        private void insertBooking(Connection conn, UUID id, Instant start, Instant end, String status) throws SQLException {
            try (PreparedStatement stmt = conn.prepareStatement("""
                INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                      start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                      duration_minutes_snapshot, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 5000, 'Corte', 30, ?, NOW(), NOW())
                """)) {
                stmt.setObject(1, id);
                stmt.setObject(2, orgId);
                stmt.setObject(3, profId);
                stmt.setObject(4, serviceId);
                stmt.setObject(5, customerId);
                stmt.setObject(6, java.sql.Timestamp.from(start));
                stmt.setObject(7, java.sql.Timestamp.from(end));
                stmt.setString(8, status);
                stmt.executeUpdate();
            }
        }
    }

    @Nested
    @DisplayName("3. Multi-tenant Composite Foreign Keys & Checks")
    class MultiTenantFkAndCheckTests {

        @Test
        @DisplayName("Fails when booking.organization_id diverges from professional.organization_id")
        void crossOrgProfessionalFkRejected() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T10:30:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
                 PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                          start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                          duration_minutes_snapshot, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 5000, 'Corte', 30, 'CONFIRMED', NOW(), NOW())
                    """)) {
                stmt.setObject(1, UUID.randomUUID());
                stmt.setObject(2, orgId2); // DIVERGENT orgId!
                stmt.setObject(3, profId); // belongs to orgId
                stmt.setObject(4, serviceId);
                stmt.setObject(5, customerId);
                stmt.setObject(6, java.sql.Timestamp.from(t1));
                stmt.setObject(7, java.sql.Timestamp.from(t2));

                SQLException ex = assertThrows(SQLException.class, stmt::executeUpdate);
                assertEquals("23503", ex.getSQLState(), "Expected foreign_key_violation (23503)");
            }
        }

        @Test
        @DisplayName("Fails when time_off.organization_id diverges from professional.organization_id")
        void crossOrgTimeOffFkRejected() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T12:00:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
                 PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO time_off (id, organization_id, professional_id, start_date_time, end_date_time, created_at)
                    VALUES (?, ?, ?, ?, ?, NOW())
                    """)) {
                stmt.setObject(1, UUID.randomUUID());
                stmt.setObject(2, orgId2); // DIVERGENT orgId!
                stmt.setObject(3, profId);
                stmt.setObject(4, java.sql.Timestamp.from(t1));
                stmt.setObject(5, java.sql.Timestamp.from(t2));

                SQLException ex = assertThrows(SQLException.class, stmt::executeUpdate);
                assertEquals("23503", ex.getSQLState(), "Expected foreign_key_violation (23503)");
            }
        }

        @Test
        @DisplayName("Fails check constraint when duration_minutes_snapshot is not a multiple of 5")
        void durationNotMultipleOfFiveRejected() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T10:33:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
                 PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                          start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                          duration_minutes_snapshot, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 5000, 'Corte', 33, 'CONFIRMED', NOW(), NOW())
                    """)) {
                stmt.setObject(1, UUID.randomUUID());
                stmt.setObject(2, orgId);
                stmt.setObject(3, profId);
                stmt.setObject(4, serviceId);
                stmt.setObject(5, customerId);
                stmt.setObject(6, java.sql.Timestamp.from(t1));
                stmt.setObject(7, java.sql.Timestamp.from(t2));

                SQLException ex = assertThrows(SQLException.class, stmt::executeUpdate);
                assertEquals("23514", ex.getSQLState(), "Expected check_violation (23514)");
            }
        }

        @Test
        @DisplayName("Fails check constraint when time_off start_date_time >= end_date_time")
        void timeOffStartAfterEndRejected() throws Exception {
            Instant t1 = Instant.parse("2026-12-01T12:00:00Z");
            Instant t2 = Instant.parse("2026-12-01T10:00:00Z");

            try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
                 PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO time_off (id, organization_id, professional_id, start_date_time, end_date_time, created_at)
                    VALUES (?, ?, ?, ?, ?, NOW())
                    """)) {
                stmt.setObject(1, UUID.randomUUID());
                stmt.setObject(2, orgId);
                stmt.setObject(3, profId);
                stmt.setObject(4, java.sql.Timestamp.from(t1));
                stmt.setObject(5, java.sql.Timestamp.from(t2));

                SQLException ex = assertThrows(SQLException.class, stmt::executeUpdate);
                assertEquals("23514", ex.getSQLState(), "Expected check_violation (23514)");
            }
        }
    }

    @Nested
    @DisplayName("4. RLS & Permissions for smartschedule_app")
    class RlsAndPermissionsTests {

        @Test
        @DisplayName("smartschedule_app can insert, select, update, and delete in time_off and bookings")
        void appUserDmlAllowed() throws Exception {
            Instant t1 = Instant.parse("2026-12-02T10:00:00Z");
            Instant t2 = Instant.parse("2026-12-02T10:30:00Z");
            UUID bookingId = UUID.randomUUID();
            UUID timeOffId = UUID.randomUUID();

            try (Connection conn = DriverManager.getConnection(PG_URL, APP_USER, APP_PASS)) {
                // Insert booking
                try (PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                          start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                          duration_minutes_snapshot, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 5000, 'Corte', 30, 'CONFIRMED', NOW(), NOW())
                    """)) {
                    stmt.setObject(1, bookingId);
                    stmt.setObject(2, orgId);
                    stmt.setObject(3, profId);
                    stmt.setObject(4, serviceId);
                    stmt.setObject(5, customerId);
                    stmt.setObject(6, java.sql.Timestamp.from(t1));
                    stmt.setObject(7, java.sql.Timestamp.from(t2));
                    assertEquals(1, stmt.executeUpdate());
                }

                // Update booking
                try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE bookings SET status = 'COMPLETED' WHERE id = ?")) {
                    stmt.setObject(1, bookingId);
                    assertEquals(1, stmt.executeUpdate());
                }

                // Select booking
                try (PreparedStatement stmt = conn.prepareStatement(
                    "SELECT status FROM bookings WHERE id = ?")) {
                    stmt.setObject(1, bookingId);
                    ResultSet rs = stmt.executeQuery();
                    assertTrue(rs.next());
                    assertEquals("COMPLETED", rs.getString("status"));
                }

                // Insert time_off
                try (PreparedStatement stmt = conn.prepareStatement("""
                    INSERT INTO time_off (id, organization_id, professional_id, start_date_time, end_date_time, reason, created_at)
                    VALUES (?, ?, ?, ?, ?, 'Férias', NOW())
                    """)) {
                    stmt.setObject(1, timeOffId);
                    stmt.setObject(2, orgId);
                    stmt.setObject(3, profId);
                    stmt.setObject(4, java.sql.Timestamp.from(t1.plus(1, ChronoUnit.DAYS)));
                    stmt.setObject(5, java.sql.Timestamp.from(t2.plus(1, ChronoUnit.DAYS)));
                    assertEquals(1, stmt.executeUpdate());
                }

                // Delete time_off & booking
                try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM time_off WHERE id = ?")) {
                    stmt.setObject(1, timeOffId);
                    assertEquals(1, stmt.executeUpdate());
                }

                try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM bookings WHERE id = ?")) {
                    stmt.setObject(1, bookingId);
                    assertEquals(1, stmt.executeUpdate());
                }
            }
        }
    }

    @Nested
    @DisplayName("5. Spring Data JPA Repositories")
    class RepositoryQueriesTests {

        @Test
        @DisplayName("BookingRepository finds occupied bookings intersecting range")
        void findOccupiedBookingsIntersectingRange() {
            Instant now = Instant.parse("2026-12-03T10:00:00Z");
            Instant end = now.plus(30, ChronoUnit.MINUTES);

            BookingEntity b1 = new BookingEntity(
                UUID.randomUUID(), orgId, profId, serviceId, customerId,
                now, end, 5000, "Corte", 30, BookingStatus.CONFIRMED,
                null, null, now, now
            );
            bookingRepository.save(b1);

            List<BookingEntity> occupied = bookingRepository.findOccupiedBookingsIntersecting(
                orgId, profId,
                List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED, BookingStatus.NO_SHOW),
                now.minus(15, ChronoUnit.MINUTES),
                now.plus(15, ChronoUnit.MINUTES)
            );

            assertEquals(1, occupied.size());
            assertEquals(b1.getId(), occupied.get(0).getId());
        }

        @Test
        @DisplayName("TimeOffRepository finds conflicting time_offs intersecting range")
        void findConflictingTimeOffsRange() {
            Instant start = Instant.parse("2026-12-04T12:00:00Z");
            Instant end   = start.plus(2, ChronoUnit.HOURS);

            TimeOffEntity t1 = new TimeOffEntity(
                UUID.randomUUID(), orgId, profId, start, end, "Almoço longo", start
            );
            timeOffRepository.save(t1);

            List<TimeOffEntity> conflicts = timeOffRepository.findConflictingTimeOffs(
                orgId, profId,
                start.plus(30, ChronoUnit.MINUTES),
                start.plus(90, ChronoUnit.MINUTES)
            );

            assertEquals(1, conflicts.size());
            assertEquals(t1.getId(), conflicts.get(0).getId());
        }
    }
}
