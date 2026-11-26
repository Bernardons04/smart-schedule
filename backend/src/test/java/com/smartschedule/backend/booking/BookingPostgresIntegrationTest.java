package com.smartschedule.backend.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
import com.smartschedule.backend.booking.dto.TimeOffResponse;
import com.smartschedule.backend.booking.exception.BookingConflictException;
import com.smartschedule.backend.booking.service.BookingService;
import com.smartschedule.backend.booking.service.TimeOffService;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Integration tests for Booking and TimeOff services against real PostgreSQL 17 (port 5433).
 * Exercises persistence of immutable snapshots, conditional phone update, and GiST exclusion handling.
 */
@SpringBootTest
@ActiveProfiles("local")
class BookingPostgresIntegrationTest {

    private static final String PG_URL      = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",          () -> PG_URL);
        registry.add("spring.datasource.username",     () -> FLYWAY_USER);
        registry.add("spring.datasource.password",     () -> FLYWAY_PASS);
        registry.add("spring.flyway.enabled",          () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private BookingService bookingService;

    @Autowired
    private TimeOffService timeOffService;

    @Autowired
    private UserRepository userRepository;

    private UUID orgId;
    private UUID customerAuthId;
    private UUID customerId;
    private UUID profAuthId;
    private UUID profUserId;
    private UUID profId;
    private UUID serviceId;

    @BeforeEach
    void setUp() throws Exception {
        orgId          = UUID.randomUUID();
        customerAuthId = UUID.randomUUID();
        customerId     = UUID.randomUUID();
        profAuthId     = UUID.randomUUID();
        profUserId     = UUID.randomUUID();
        profId         = UUID.randomUUID();
        serviceId      = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            // Customer without phone initially
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'booking-cust-%s@test.com', 'Cliente Teste', NULL, NOW(), NOW())
                """.formatted(customerId, customerAuthId, customerId.toString().substring(0, 8)));

            // Professional user
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'booking-prof-%s@test.com', 'Profissional Teste', '+5511999990000', NOW(), NOW())
                """.formatted(profUserId, profAuthId, profUserId.toString().substring(0, 8)));

            // Organization
            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'Org Booking Test', 'org-booking-%s', 2, NOW(), NOW())
                """.formatted(orgId, orgId.toString().substring(0, 8)));

            // Member
            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgId, profUserId));

            // Professional
            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, bio, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', 'Bio', true, NOW(), NOW())
                """.formatted(profId, orgId, profUserId));

            // Service: 45 min, 5500 cents
            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Barba Terapia', 5500, 45, true, NOW(), NOW())
                """.formatted(serviceId, orgId));

            // Associate
            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, serviceId, orgId));

            // Working hours: Monday to Sunday 08:00 to 18:00
            for (int d = 1; d <= 7; d++) {
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', %d, '08:00:00', '18:00:00', NOW())
                    """.formatted(UUID.randomUUID(), profId, d));
            }
        }
    }

    @AfterEach
    void cleanUp() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("DELETE FROM bookings WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM time_off WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM working_hours WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM professional_services WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM services WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM professionals WHERE id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM organization_members WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM organizations WHERE id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM users WHERE id IN ('%s', '%s')".formatted(customerId, profUserId));
        }
    }

    @Test
    @DisplayName("Persists booking with immutable snapshots and updates customer phone conditionally")
    void createBookingPersistsSnapshotsAndPhone() {
        LocalDate futureDate = LocalDate.now().plusDays(10);
        Instant startTime = futureDate.atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        CreateBookingRequest req = new CreateBookingRequest(profId, serviceId, startTime, "+5511988887777");
        BookingResponse res = bookingService.createBooking(customerAuthId, orgId, req);

        assertNotNull(res);
        assertEquals(5500, res.priceCentsSnapshot());
        assertEquals("Barba Terapia", res.serviceNameSnapshot());
        assertEquals(45, res.durationMinutesSnapshot());

        // Verify customer phone was updated in database
        UserEntity updatedCust = userRepository.findById(customerId).orElseThrow();
        assertEquals("+5511988887777", updatedCust.getPhone());
    }

    @Test
    @DisplayName("Pre-validation and lock reject colliding booking with BookingConflictException")
    void collidingBookingThrowsConflict() {
        LocalDate futureDate = LocalDate.now().plusDays(10);
        Instant startTime = futureDate.atTime(14, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        CreateBookingRequest req1 = new CreateBookingRequest(profId, serviceId, startTime, "+5511988887777");
        bookingService.createBooking(customerAuthId, orgId, req1);

        // Try booking overlapping: 14:30 (service is 45 min, so 14:00-14:45 overlaps with 14:30-15:15)
        Instant overlapStart = futureDate.atTime(14, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        CreateBookingRequest req2 = new CreateBookingRequest(profId, serviceId, overlapStart, "+5511988887777");

        assertThrows(BookingConflictException.class, () ->
            bookingService.createBooking(customerAuthId, orgId, req2)
        );
    }

    @Test
    @DisplayName("TimeOff creation rejects when colliding with existing active booking")
    void timeOffRejectsOnActiveBooking() {
        LocalDate futureDate = LocalDate.now().plusDays(10);
        Instant startTime = futureDate.atTime(16, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        CreateBookingRequest req1 = new CreateBookingRequest(profId, serviceId, startTime, "+5511988887777");
        bookingService.createBooking(customerAuthId, orgId, req1);

        // Try creating time_off overlapping: 15:30 to 17:00
        Instant tStart = futureDate.atTime(15, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant tEnd   = futureDate.atTime(17, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        CreateTimeOffRequest timeOffReq = new CreateTimeOffRequest(tStart, tEnd, "Consulta médica");

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () ->
            timeOffService.createTimeOff(profAuthId, orgId, profId, timeOffReq)
        );
        assertEquals("Não é possível bloquear o horário pois existem agendamentos ativos no período selecionado", ex.getMessage());
    }
}
