package com.smartschedule.backend.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.smartschedule.backend.booking.dto.OrganizationMetricsResponse;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.service.MetricsService;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("local")
@Transactional
class MetricsPostgresIntegrationTest {

    private static final String PG_URL      = "jdbc:postgresql://127.0.0.1:5433/smartschedule";
    private static final String FLYWAY_USER = "postgres";
    private static final String FLYWAY_PASS = "postgres";

    @org.springframework.test.context.DynamicPropertySource
    static void configureProperties(org.springframework.test.context.DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",          () -> PG_URL);
        registry.add("spring.datasource.username",     () -> FLYWAY_USER);
        registry.add("spring.datasource.password",     () -> FLYWAY_PASS);
        registry.add("spring.flyway.enabled",          () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
    }

    @Autowired
    private MetricsService metricsService;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private ProfessionalRepository professionalRepository;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private Clock clock;

    private UUID ownerAuthId;
    private UUID collabAuthId;
    private UUID strangerAuthId;
    private UUID orgId;
    private UUID prof1Id;
    private UUID prof2Id;
    private UUID service1Id;

    @BeforeEach
    void setUp() {
        ownerAuthId = UUID.randomUUID();
        collabAuthId = UUID.randomUUID();
        strangerAuthId = UUID.randomUUID();
        Instant now = clock.instant();

        // 1. Create Organization
        OrganizationEntity org = new OrganizationEntity(
            UUID.randomUUID(),
            "Clinica Metricas Test",
            "clinica-metricas-" + UUID.randomUUID().toString().substring(0, 8),
            null,
            null,
            "Rua das Metricas, 100",
            "+5511999990000",
            2,
            now,
            now
        );
        org = organizationRepository.saveAndFlush(org);
        orgId = org.getId();

        // 2. Create Owner User
        UserEntity ownerUser = new UserEntity(
            UUID.randomUUID(),
            ownerAuthId,
            "owner.metrics." + UUID.randomUUID().toString().substring(0, 8) + "@example.com",
            "Owner User",
            null,
            "+5511988880001",
            now,
            now
        );
        ownerUser = userRepository.saveAndFlush(ownerUser);

        // 3. Create Collaborator User
        UserEntity collabUser = new UserEntity(
            UUID.randomUUID(),
            collabAuthId,
            "collab.metrics." + UUID.randomUUID().toString().substring(0, 8) + "@example.com",
            "Collab User",
            null,
            "+5511988880002",
            now,
            now
        );
        collabUser = userRepository.saveAndFlush(collabUser);

        // 4. Create Stranger User
        UserEntity strangerUser = new UserEntity(
            UUID.randomUUID(),
            strangerAuthId,
            "stranger.metrics." + UUID.randomUUID().toString().substring(0, 8) + "@example.com",
            "Stranger User",
            null,
            "+5511988880003",
            now,
            now
        );
        userRepository.saveAndFlush(strangerUser);

        // 5. Memberships
        MembershipEntity ownerMembership = new MembershipEntity(
            new com.smartschedule.backend.organization.entity.MembershipId(orgId, ownerUser.getId()),
            MemberRole.OWNER,
            true,
            now
        );
        membershipRepository.saveAndFlush(ownerMembership);

        MembershipEntity collabMembership = new MembershipEntity(
            new com.smartschedule.backend.organization.entity.MembershipId(orgId, collabUser.getId()),
            MemberRole.COLLABORATOR,
            true,
            now
        );
        membershipRepository.saveAndFlush(collabMembership);

        // 6. Professionals
        ProfessionalEntity prof1 = new ProfessionalEntity(UUID.randomUUID(), orgId, ownerUser.getId(), "Bio 1", true, now, now);
        prof1 = professionalRepository.saveAndFlush(prof1);
        prof1Id = prof1.getId();

        ProfessionalEntity prof2 = new ProfessionalEntity(UUID.randomUUID(), orgId, collabUser.getId(), "Bio 2", true, now, now);
        prof2 = professionalRepository.saveAndFlush(prof2);
        prof2Id = prof2.getId();

        // 7. Service
        ServiceEntity service1 = new ServiceEntity(
            UUID.randomUUID(),
            orgId,
            "Consulta Geral",
            "Descricao",
            null,
            10000, // R$ 100,00
            "BRL",
            30,
            true,
            now,
            now
        );
        service1 = serviceRepository.saveAndFlush(service1);
        service1Id = service1.getId();
    }

    @Test
    @DisplayName("should compute real aggregated metrics in PostgreSQL with half-open intervals and resolved rates")
    void shouldComputeRealAggregatedMetrics() {
        Instant now = clock.instant();
        ZonedDateTime nowSp = now.atZone(TimeConfig.DEFAULT_ZONE);
        LocalDate today = nowSp.toLocalDate();

        UserEntity customer = userRepository.findByAuthId(ownerAuthId).orElseThrow();

        // 1. Completed booking 5 days ago (prof 1, R$ 100)
        Instant start5dAgo = today.minusDays(5).atTime(10, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end5dAgo = start5dAgo.plusSeconds(1800);
        createBooking(orgId, prof1Id, service1Id, customer.getId(), start5dAgo, end5dAgo, 10000, BookingStatus.COMPLETED);

        // 2. Completed booking 2 days ago (prof 2, R$ 100)
        Instant start2dAgo = today.minusDays(2).atTime(14, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end2dAgo = start2dAgo.plusSeconds(1800);
        createBooking(orgId, prof2Id, service1Id, customer.getId(), start2dAgo, end2dAgo, 10000, BookingStatus.COMPLETED);

        // 3. No-Show booking 1 day ago (prof 1)
        Instant start1dAgo = today.minusDays(1).atTime(11, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end1dAgo = start1dAgo.plusSeconds(1800);
        createBooking(orgId, prof1Id, service1Id, customer.getId(), start1dAgo, end1dAgo, 10000, BookingStatus.NO_SHOW);

        // 4. Canceled booking yesterday (prof 2)
        Instant startCancel = today.minusDays(1).atTime(16, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant endCancel = startCancel.plusSeconds(1800);
        createBooking(orgId, prof2Id, service1Id, customer.getId(), startCancel, endCancel, 10000, BookingStatus.CANCELED);

        // 5. Confirmed past booking without conclusion -> Operational pending completion!
        Instant startPastConfirmed = now.minusSeconds(7200); // 2 hours ago
        Instant endPastConfirmed = now.minusSeconds(3600); // ended 1 hour ago
        createBooking(orgId, prof1Id, service1Id, customer.getId(), startPastConfirmed, endPastConfirmed, 10000, BookingStatus.CONFIRMED);

        // Execute OWNER global query for 7d
        OrganizationMetricsResponse ownerMetrics = metricsService.getOrganizationMetrics(ownerAuthId, orgId, "7d", null);

        // A. Operational gauge
        assertThat(ownerMetrics.operational().pendingCompletionCount()).isEqualTo(1L);

        // B. Period metrics
        assertThat(ownerMetrics.period().totalRevenueCents()).isEqualTo(20000L); // 2 COMPLETED * 10000 = R$ 200,00
        assertThat(ownerMetrics.period().completedCount()).isEqualTo(2L);
        assertThat(ownerMetrics.period().totalBookings()).isEqualTo(5L); // 2 COMPLETED + 1 NO_SHOW + 1 CANCELED + 1 CONFIRMED

        // noShowRate = 1 / (2 completed + 1 noShow) * 100 = 33.3%
        assertThat(ownerMetrics.period().noShowRate()).isEqualTo(33.3);

        // cancellationRate = 1 / (2 completed + 1 noShow + 1 canceled) * 100 = 25.0%
        assertThat(ownerMetrics.period().cancellationRate()).isEqualTo(25.0);

        assertThat(ownerMetrics.period().averageTicketCents()).isEqualTo(10000L);
        assertThat(ownerMetrics.period().dailyTimeline()).hasSize(7);

        // C. COLLABORATOR query (must see only prof 2 data)
        OrganizationMetricsResponse collabMetrics = metricsService.getOrganizationMetrics(collabAuthId, orgId, "7d", null);

        // Collab has 0 pending bookings
        assertThat(collabMetrics.operational().pendingCompletionCount()).isEqualTo(0L);
        // Collab has 1 COMPLETED (R$ 100), 0 NO_SHOW, 1 CANCELED
        assertThat(collabMetrics.period().totalRevenueCents()).isEqualTo(10000L);
        assertThat(collabMetrics.period().completedCount()).isEqualTo(1L);
        assertThat(collabMetrics.period().totalBookings()).isEqualTo(2L);
        assertThat(collabMetrics.period().noShowRate()).isEqualTo(0.0);
        // Collab cancellation rate = 1 / (1 + 0 + 1) * 100 = 50.0%
        assertThat(collabMetrics.period().cancellationRate()).isEqualTo(50.0);
    }

    @Test
    @DisplayName("should isolate tenant and deny unauthorized user with 404")
    void shouldDenyUnauthorizedUser() {
        org.junit.jupiter.api.Assertions.assertThrows(
            NotOrganizationMemberException.class,
            () -> metricsService.getOrganizationMetrics(strangerAuthId, orgId, "30d", null)
        );
    }

    private void createBooking(UUID orgId, UUID profId, UUID serviceId, UUID customerId,
                               Instant start, Instant end, int priceCents, BookingStatus status) {
        BookingEntity b = new BookingEntity(
            UUID.randomUUID(),
            orgId,
            profId,
            serviceId,
            customerId,
            start,
            end,
            priceCents,
            "Consulta Geral",
            30,
            status,
            status == BookingStatus.CANCELED ? start : null,
            null,
            clock.instant(),
            clock.instant()
        );
        bookingRepository.saveAndFlush(b);
    }
}
