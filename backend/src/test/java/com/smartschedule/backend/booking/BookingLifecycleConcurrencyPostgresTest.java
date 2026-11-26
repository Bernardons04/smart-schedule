package com.smartschedule.backend.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.UpdateBookingStatusRequest;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.exception.BookingConflictException;
import com.smartschedule.backend.booking.service.BookingService;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
 * Integration test for booking lifecycle concurrency: cancel vs complete race.
 * Uses real PostgreSQL 17 (port 5433) and pessimistic WRITE locks.
 */
@SpringBootTest
@ActiveProfiles("local")
class BookingLifecycleConcurrencyPostgresTest {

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

    private UUID orgId;
    private UUID custAuthId;
    private UUID custUserId;
    private UUID ownerAuthId;
    private UUID ownerUserId;
    private UUID profAuthId;
    private UUID profUserId;
    private UUID profId;
    private UUID serviceId;

    @BeforeEach
    void setUp() throws Exception {
        orgId        = UUID.randomUUID();
        custAuthId   = UUID.randomUUID();
        custUserId   = UUID.randomUUID();
        ownerAuthId  = UUID.randomUUID();
        ownerUserId  = UUID.randomUUID();
        profAuthId   = UUID.randomUUID();
        profUserId   = UUID.randomUUID();
        profId       = UUID.randomUUID();
        serviceId    = UUID.randomUUID();

        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'lc-cust-%s@test.com', 'Cliente LC', '+5511900000001', NOW(), NOW())
                """.formatted(custUserId, custAuthId, custUserId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'lc-owner-%s@test.com', 'Owner LC', '+5511900000002', NOW(), NOW())
                """.formatted(ownerUserId, ownerAuthId, ownerUserId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO users (id, auth_id, email, name, phone, created_at, updated_at)
                VALUES ('%s', '%s', 'lc-prof-%s@test.com', 'Prof LC', '+5511900000003', NOW(), NOW())
                """.formatted(profUserId, profAuthId, profUserId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO organizations (id, name, slug, cancellation_notice_hours, created_at, updated_at)
                VALUES ('%s', 'Org LC Test', 'org-lc-%s', 2, NOW(), NOW())
                """.formatted(orgId, orgId.toString().substring(0, 8)));

            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'OWNER', true, NOW())
                """.formatted(orgId, ownerUserId));

            stmt.execute("""
                INSERT INTO organization_members (organization_id, user_id, role, is_active, created_at)
                VALUES ('%s', '%s', 'COLLABORATOR', true, NOW())
                """.formatted(orgId, profUserId));

            stmt.execute("""
                INSERT INTO professionals (id, organization_id, user_id, bio, is_active, created_at, updated_at)
                VALUES ('%s', '%s', '%s', 'Bio', true, NOW(), NOW())
                """.formatted(profId, orgId, profUserId));

            stmt.execute("""
                INSERT INTO services (id, organization_id, name, price_cents, currency, duration_minutes, is_active, created_at, updated_at)
                VALUES ('%s', '%s', 'Corte LC', 4500, 'BRL', 30, true, NOW(), NOW())
                """.formatted(serviceId, orgId));

            stmt.execute("""
                INSERT INTO professional_services (professional_id, service_id, organization_id)
                VALUES ('%s', '%s', '%s')
                """.formatted(profId, serviceId, orgId));

            // Working hours: Mon-Sat 08:00-18:00 (ISO 1-6)
            for (int day = 1; day <= 6; day++) {
                stmt.execute("""
                    INSERT INTO working_hours (id, professional_id, day_of_week, start_time, end_time, created_at)
                    VALUES ('%s', '%s', %d, '08:00', '18:00', NOW())
                    """.formatted(UUID.randomUUID(), profId, day));
            }
        }
    }

    @AfterEach
    void tearDown() throws Exception {
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("DELETE FROM bookings WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM time_off WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM working_hours WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM professional_services WHERE professional_id = '%s'".formatted(profId));
            stmt.execute("DELETE FROM services WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM professionals WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM organization_members WHERE organization_id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM organizations WHERE id = '%s'".formatted(orgId));
            stmt.execute("DELETE FROM users WHERE id IN ('%s','%s','%s')".formatted(custUserId, ownerUserId, profUserId));
        }
    }

    @Test
    @DisplayName("Cancel vs Complete race: pessimistic lock serializes — exactly one wins, second sees terminal state")
    void cancelVsCompleteConcurrencySerializedByLock() throws Exception {
        UUID bookingId = UUID.randomUUID();
        LocalDate pastDate = LocalDate.now().minusDays(2);
        Instant slotStart = pastDate.atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant slotEnd   = pastDate.atTime(10, 30).atZone(TimeConfig.DEFAULT_ZONE).toInstant();

        // Directly insert a past CONFIRMED booking in DB so both COMPLETE (past end_time) and CANCEL are temporally valid
        try (Connection conn = DriverManager.getConnection(PG_URL, FLYWAY_USER, FLYWAY_PASS);
             Statement stmt  = conn.createStatement()) {
            stmt.execute("""
                INSERT INTO bookings (id, organization_id, professional_id, service_id, customer_user_id,
                                      start_time, end_time, price_cents_snapshot, service_name_snapshot,
                                      duration_minutes_snapshot, status, created_at, updated_at)
                VALUES ('%s', '%s', '%s', '%s', '%s', '%s', '%s', 4500, 'Corte LC', 30, 'CONFIRMED', NOW(), NOW())
                """.formatted(bookingId, orgId, profId, serviceId, custUserId, slotStart, slotEnd));
        }

        int threads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger rejectedCount = new AtomicInteger(0);
        AtomicReference<Throwable> unexpectedError = new AtomicReference<>();

        // Thread 1: OWNER cancels administratively
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.cancelByStaff(ownerAuthId, orgId, bookingId);
                successCount.incrementAndGet();
            } catch (BusinessRuleException ex) {
                // Terminal state rejection — expected when second
                rejectedCount.incrementAndGet();
            } catch (Exception ex) {
                unexpectedError.compareAndSet(null, ex);
            }
        });

        // Thread 2: OWNER marks COMPLETED
        executor.submit(() -> {
            readyLatch.countDown();
            try {
                startLatch.await();
                bookingService.updateStatus(ownerAuthId, orgId, bookingId,
                    new UpdateBookingStatusRequest(BookingStatus.COMPLETED));
                successCount.incrementAndGet();
            } catch (BusinessRuleException ex) {
                // Terminal state rejection — expected when second
                rejectedCount.incrementAndGet();
            } catch (Exception ex) {
                unexpectedError.compareAndSet(null, ex);
            }
        });

        readyLatch.await();
        startLatch.countDown();
        executor.shutdown();
        assertTrue(executor.awaitTermination(15, java.util.concurrent.TimeUnit.SECONDS));

        // No unexpected exceptions
        if (unexpectedError.get() != null) {
            throw new AssertionError("Unexpected error in concurrency test", unexpectedError.get());
        }

        assertEquals(1, successCount.get(), "Exactly 1 operation must succeed");
        assertEquals(1, rejectedCount.get(), "Exactly 1 operation must be rejected as terminal");
    }
}
