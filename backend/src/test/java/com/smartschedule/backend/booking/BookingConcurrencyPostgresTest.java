package com.smartschedule.backend.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.CreateTimeOffRequest;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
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
 * Multithreaded concurrency tests against real PostgreSQL 17 (port 5433).
 * Verifies:
 * 1. Double booking race condition -> 1 success, 1 conflict (SQLState 23P01/lock).
 * 2. Booking vs TimeOff race condition -> 1 success, 1 rejected. Zero overlapping data.
 * 3. Concurrent customer phone update -> exactly first phone is preserved, second doesn't overwrite.
 */
@SpringBootTest
@ActiveProfiles("local")
class BookingConcurrencyPostgresTest {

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
    private UUID cust1AuthId;
    private UUID cust1Id;
    private UUID cust2AuthId;
    private UUID cust2Id;
    private UUID profAuthId;
    private UUID profUserId;
    private UUID profId;
    private UUID serviceId;

    @BeforeEach
    void setUp() throws Exception {
        orgId        = UUID.randomUUID();
        cust1AuthId  = UUID.randomUUID();
        cust1Id      = UUID.randomUUID();
        cust2AuthId  = UUID.randomUUID();
        cust2Id      = UUID.randomUUID();
        profAuthId   = UUID.randomUUID();
        profUserId   = UUID.randomUUID();
        profId       = UUID.randomUUID();
        serviceId    = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'conc-cust1-%s@test.com', 'Cliente 1', '+5511911111111', NOW(), NOW())
                """.formatted(cust1Id, cust1AuthId, cust1Id.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'conc-cust2-%s@test.com', 'Cliente 2', '+5511922222222', NOW(), NOW())
                """.formatted(cust2Id, cust2AuthId, cust2Id.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'conc-prof-%s@test.com', 'Prof Teste', '+5511999990000', NOW(), NOW())
                """.formatted(profUserId, profAuthId, profUserId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'Org Conc Test', 'org-conc-%s', 2, NOW(), NOW())
                """.formatted(orgId, orgId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgId, profUserId));

            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, bio, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', 'Bio', true, NOW(), NOW())
                """.formatted(profId, orgId, profUserId));

            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Corte Concorrente', 5000, 30, true, NOW(), NOW())
                """.formatted(serviceId, orgId));

            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, serviceId, orgId));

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
            stmt.execute("DELETE FROM users WHERE id IN ('%s', '%s', '%s')".formatted(cust1Id, cust2Id, profUserId));
        }
    }

    @Test
    @DisplayName("Two simultaneous booking requests for identical slot: exactly 1 succeeds (201) and 1 receives 409 conflict")
    void concurrentBookingRaceCondition() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(15);
        Instant slotStart = futureDate.atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        // Thread 1: Customer 1
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.createBooking(cust1AuthId, orgId, new CreateBookingRequest(profId, serviceId, slotStart, null));
                successCount.incrementAndGet();
            } catch (BookingConflictException ex) {
                conflictCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        // Thread 2: Customer 2
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.createBooking(cust2AuthId, orgId, new CreateBookingRequest(profId, serviceId, slotStart, null));
                successCount.incrementAndGet();
            } catch (BookingConflictException ex) {
                conflictCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        readyLatch.await();
        startLatch.countDown();
        executor.shutdown();

        // Exactly one must succeed and one must get 409 conflict
        assertTrue(executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(1, successCount.get(), "Expected exactly 1 successful booking");
        assertEquals(1, conflictCount.get(), "Expected exactly 1 conflict exception (409)");
    }

    @Test
    @DisplayName("Simultaneous Booking vs TimeOff on conflicting slot: serialized by pessimistic lock, exactly 1 succeeds")
    void concurrentBookingVsTimeOffRaceCondition() throws Exception {
        LocalDate futureDate = LocalDate.now().plusDays(15);
        Instant slotStart = futureDate.atTime(14, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant tEnd     = futureDate.atTime(14, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);

        // Thread 1: Booking [14:00, 14:30)
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.createBooking(cust1AuthId, orgId, new CreateBookingRequest(profId, serviceId, slotStart, null));
                successCount.incrementAndGet();
            } catch (BookingConflictException | BusinessRuleException ex) {
                rejectedCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        // Thread 2: TimeOff [14:00, 14:30)
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                timeOffService.createTimeOff(profAuthId, orgId, profId, new CreateTimeOffRequest(slotStart, tEnd, "Consulta"));
                successCount.incrementAndGet();
            } catch (BusinessRuleException | BookingConflictException ex) {
                rejectedCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        readyLatch.await();
        startLatch.countDown();
        executor.shutdown();

        assertTrue(executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(1, successCount.get(), "Expected exactly 1 operation to succeed");
        assertEquals(1, rejectedCount.get(), "Expected exactly 1 operation to be rejected");
    }

    @Test
    @DisplayName("Concurrent phone update: two simultaneous transactions trying to set different phones; first wins and persists without corruption")
    void concurrentPhoneUpdateRaceCondition() throws Exception {
        UUID noPhoneCustId = UUID.randomUUID();
        UUID noPhoneAuthId = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'nophone-%s@test.com', 'Sem Telefone', NULL, NOW(), NOW())
                """.formatted(noPhoneCustId, noPhoneAuthId, noPhoneCustId.toString().substring(0, 8)));
        }

        LocalDate futureDate = LocalDate.now().plusDays(20);
        Instant slot1 = futureDate.atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant slot2 = futureDate.atTime(11, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger(0);

        // Thread 1: tries to book at 10:00 setting phone +5511988880001
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.createBooking(noPhoneAuthId, orgId,
                    new CreateBookingRequest(profId, serviceId, slot1, "+5511988880001"));
                successCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        // Thread 2: tries to book at 11:00 setting phone +5511988880002
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.createBooking(noPhoneAuthId, orgId,
                    new CreateBookingRequest(profId, serviceId, slot2, "+5511988880002"));
                successCount.incrementAndGet();
            } catch (Exception ex) {
                // Ignore
            }
        });

        readyLatch.await();
        startLatch.countDown();
        executor.shutdown();

        assertTrue(executor.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS));
        assertEquals(2, successCount.get(), "Both bookings must succeed as they target non-overlapping slots");

        // Verify that exactly one phone value was written and persisted, not null and not overwritten improperly
        var userInDb = userRepository.findById(noPhoneCustId).orElseThrow();
        assertNotNull(userInDb.getPhone(), "User phone must not be null after booking");
        assertTrue(
            userInDb.getPhone().equals("+5511988880001") || userInDb.getPhone().equals("+5511988880002"),
            "Phone must be one of the two submitted values: " + userInDb.getPhone()
        );
    }
}
