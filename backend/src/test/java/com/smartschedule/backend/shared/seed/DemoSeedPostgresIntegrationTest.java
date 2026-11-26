package com.smartschedule.backend.shared.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("local")
@Transactional
class DemoSeedPostgresIntegrationTest {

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
    private DemoSeedService demoSeedService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private ServiceRepository serviceRepository;

    @Autowired
    private SeedMetadataRepository seedMetadataRepository;

    @Autowired
    private Clock clock;

    private String validOwnerEmail;
    private UserEntity realOwner;

    @BeforeEach
    void setUp() {
        validOwnerEmail = "real.owner." + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        // Create pre-existing real authenticated user (auth_id not null)
        realOwner = new UserEntity(
            UUID.randomUUID(),
            UUID.randomUUID(), // auth_id NOT null
            validOwnerEmail,
            "Real Owner User",
            null,
            "+5511988887777",
            clock.instant(),
            clock.instant()
        );
        realOwner = userRepository.saveAndFlush(realOwner);
    }

    @Test
    @DisplayName("should execute seed successfully, generating exactly 150 bookings and recording provenance")
    void shouldExecuteSeedSuccessfully() {
        demoSeedService.seed(validOwnerEmail);

        // 1. Verify organization exists with fixed DEMO_ORG_ID and clean commercial data
        OrganizationEntity org = organizationRepository.findById(DemoSeedService.DEMO_ORG_ID).orElseThrow();
        assertThat(org.getSlug()).isEqualTo(DemoSeedService.DEMO_SLUG);
        assertThat(org.getAddressText()).isEqualTo("Av. Paulista, 1000 - Bela Vista, São Paulo - SP");
        assertThat(org.getContactPhone()).isEqualTo("+5511999998888");

        // 2. Verify provenance metadata was recorded
        boolean hasOrgProvenance = seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag(
            "ORGANIZATION", DemoSeedService.DEMO_ORG_ID, DemoSeedService.SEED_TAG
        );
        assertThat(hasOrgProvenance).isTrue();

        // 3. Verify real user was made OWNER
        List<MembershipEntity> memberships = membershipRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(memberships).anyMatch(m -> m.getId().getUserId().equals(realOwner.getId()) && m.getRole() == MemberRole.OWNER);

        // 4. Verify exactly 150 bookings were generated
        List<BookingEntity> bookings = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(bookings).hasSize(150);

        long completed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.COMPLETED).count();
        long noShow = bookings.stream().filter(b -> b.getStatus() == BookingStatus.NO_SHOW).count();
        long canceled = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELED).count();
        long confirmed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED).count();

        assertThat(completed).isEqualTo(103);
        assertThat(noShow).isEqualTo(13);
        assertThat(canceled).isEqualTo(8);
        assertThat(confirmed).isEqualTo(26);

        // 5. Verify pending completion booking exists (CONFIRMED with end_time < now)
        Instant now = clock.instant();
        long pendingCount = bookings.stream()
            .filter(b -> b.getStatus() == BookingStatus.CONFIRMED && b.getEndTime().isBefore(now))
            .count();
        assertThat(pendingCount).isGreaterThanOrEqualTo(1);

        // 6. Verify future bookings exist (CONFIRMED with start_time > now)
        long futureCount = bookings.stream()
            .filter(b -> b.getStatus() == BookingStatus.CONFIRMED && b.getStartTime().isAfter(now))
            .count();
        assertThat(futureCount).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("should execute re-seed idempotently without duplicating or violating constraints")
    void shouldExecuteIdempotently() {
        // Run seed 1st time
        demoSeedService.seed(validOwnerEmail);
        List<BookingEntity> firstRunBookings = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(firstRunBookings).hasSize(150);

        // Run seed 2nd time (must teardown demo cleanly and recreate exactly 150 bookings)
        demoSeedService.seed(validOwnerEmail);
        List<BookingEntity> secondRunBookings = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(secondRunBookings).hasSize(150);
    }

    @Test
    @DisplayName("should reject seed if owner user does not exist in public.users")
    void shouldRejectNonExistentOwner() {
        assertThatThrownBy(() -> demoSeedService.seed("non.existent@example.com"))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("não encontrado em public.users");
    }

    @Test
    @DisplayName("should reject seed if owner user has no authenticated identity (auth_id is null)")
    void shouldRejectUnauthenticatedOwner() {
        UserEntity unauthenticatedUser = new UserEntity(
            UUID.randomUUID(),
            null, // auth_id is NULL
            "unauthenticated@example.com",
            "Unauth User",
            null,
            "+5511988886666",
            clock.instant(),
            clock.instant()
        );
        userRepository.saveAndFlush(unauthenticatedUser);

        assertThatThrownBy(() -> demoSeedService.seed("unauthenticated@example.com"))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("não possui identidade autenticada");
    }

    @Test
    @DisplayName("should abort and protect non-seed organization if slug conflict occurs without provenance")
    void shouldAbortIfSlugConflictWithoutProvenance() {
        OrganizationEntity rogueOrg = new OrganizationEntity(
            UUID.randomUUID(),
            "Rogue Demo Org",
            DemoSeedService.DEMO_SLUG,
            null,
            null,
            "Rua Alheia, 500",
            "+5511911112222",
            2,
            clock.instant(),
            clock.instant()
        );
        organizationRepository.saveAndFlush(rogueOrg);

        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Conflito de segurança");
    }

    @Test
    @DisplayName("should abort and rollback if foreign booking exists in demo organization without seed metadata")
    void shouldAbortAndRollbackIfForeignBookingExistsInDemoOrg() {
        // 1. Initial successful seed
        demoSeedService.seed(validOwnerEmail);

        // 2. Insert a real external booking in the demo organization WITHOUT seed_metadata
        Instant now = clock.instant();
        BookingEntity foreignBooking = new BookingEntity(
            UUID.randomUUID(),
            DemoSeedService.DEMO_ORG_ID,
            DemoSeedServiceImpl.PROF1_ID,
            DemoSeedServiceImpl.SERVICE_CORTE_ID,
            realOwner.getId(),
            now.plusSeconds(3600),
            now.plusSeconds(5400),
            5000,
            "Corte Clássico",
            30,
            BookingStatus.CONFIRMED,
            null,
            null,
            now,
            now
        );
        foreignBooking = bookingRepository.saveAndFlush(foreignBooking);

        // 3. Attempt re-seed: MUST fail-closed because of the foreign booking
        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Booking")
            .hasMessageContaining("não possui proveniência em seed_metadata");

        // 4. Verify foreign booking was PRESERVED (not deleted)
        assertThat(bookingRepository.existsById(foreignBooking.getId())).isTrue();
    }

    @Test
    @DisplayName("should abort and rollback if foreign service exists in demo organization without seed metadata")
    void shouldAbortAndRollbackIfForeignServiceExistsInDemoOrg() {
        demoSeedService.seed(validOwnerEmail);

        Instant now = clock.instant();
        ServiceEntity foreignService = new ServiceEntity(
            UUID.randomUUID(),
            DemoSeedService.DEMO_ORG_ID,
            "Serviço Extra Manual",
            "Serviço criado por usuário real",
            null,
            9000,
            "BRL",
            45,
            true,
            now,
            now
        );
        foreignService = serviceRepository.saveAndFlush(foreignService);

        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Serviço")
            .hasMessageContaining("não possui proveniência em seed_metadata");

        assertThat(serviceRepository.existsById(foreignService.getId())).isTrue();
    }

    @Test
    @DisplayName("should abort and rollback if foreign membership exists in demo organization without seed metadata")
    void shouldAbortAndRollbackIfForeignMembershipExistsInDemoOrg() {
        demoSeedService.seed(validOwnerEmail);

        Instant now = clock.instant();
        UserEntity extraUser = new UserEntity(
            UUID.randomUUID(),
            UUID.randomUUID(),
            "membro.extra@example.com",
            "Membro Extra",
            null,
            "+5511977778888",
            now,
            now
        );
        extraUser = userRepository.saveAndFlush(extraUser);

        MembershipEntity foreignMembership = new MembershipEntity(
            new MembershipId(DemoSeedService.DEMO_ORG_ID, extraUser.getId()),
            MemberRole.COLLABORATOR,
            true,
            now
        );
        membershipRepository.saveAndFlush(foreignMembership);

        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Membro")
            .hasMessageContaining("não possui proveniência em seed_metadata");

        assertThat(membershipRepository.existsById(foreignMembership.getId())).isTrue();
    }

    @Test
    @DisplayName("should abort if synthetic user exists without seed metadata provenance")
    void shouldAbortIfSyntheticUserExistsWithoutSeedProvenance() {
        // Create user with synthetic email but without seed_metadata
        UserEntity unseededProf = new UserEntity(
            UUID.randomUUID(),
            null,
            "carlos.barbeiro@seed.smartschedule.local",
            "Carlos Falso",
            null,
            "+5511988880000",
            clock.instant(),
            clock.instant()
        );
        userRepository.saveAndFlush(unseededProf);

        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Usuário existente")
            .hasMessageContaining("não possui proveniência em seed_metadata");
    }

    @Test
    @DisplayName("should produce 150 calibrated bookings within valid business hours [08:00, 18:00) with no Sundays")
    void shouldProduce150BookingsWithinBusinessHoursAndNoSundays() {
        demoSeedService.seed(validOwnerEmail);

        List<BookingEntity> bookings = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(bookings).hasSize(150);

        for (BookingEntity b : bookings) {
            ZonedDateTime startSp = b.getStartTime().atZone(TimeConfig.DEFAULT_ZONE);
            ZonedDateTime endSp = b.getEndTime().atZone(TimeConfig.DEFAULT_ZONE);

            assertThat(startSp.getDayOfWeek())
                .as("No booking should be on Sunday: %s", b.getId())
                .isNotEqualTo(DayOfWeek.SUNDAY);

            assertThat(startSp.toLocalTime().isBefore(LocalTime.of(8, 0)))
                .as("Start time should not be before 08:00: %s", b.getId())
                .isFalse();

            assertThat(endSp.toLocalTime().isAfter(LocalTime.of(18, 0)))
                .as("End time should not be after 18:00: %s", b.getId())
                .isFalse();
        }
    }

    @Test
    @DisplayName("should abort and rollback if orphan seed metadata points to a non-existent entity")
    void shouldAbortAndRollbackIfOrphanSeedMetadataExists() {
        // 1. Initial successful seed
        demoSeedService.seed(validOwnerEmail);
        int initialBookingsCount = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID).size();
        assertThat(initialBookingsCount).isEqualTo(150);

        // 2. Insert an orphan seed_metadata record pointing to a non-existent BOOKING UUID
        UUID orphanBookingId = UUID.randomUUID();
        seedMetadataRepository.saveAndFlush(
            new SeedMetadataEntity("BOOKING", orphanBookingId, DemoSeedService.SEED_TAG, clock.instant())
        );

        // 3. Attempt re-seed: MUST fail-closed because of the orphan metadata
        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Metadado de BOOKING")
            .hasMessageContaining("aponta para entidade inexistente (órfão)");

        // 4. Verify existing demo organization records were PRESERVED intact (no deletions occurred)
        List<BookingEntity> bookingsAfterAbort = bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID);
        assertThat(bookingsAfterAbort).hasSize(150);
    }

    @Test
    @DisplayName("should abort and rollback if seed metadata points to an entity belonging to another organization")
    void shouldAbortAndRollbackIfSeedMetadataPointsToEntityInAnotherOrganization() {
        // 1. Initial successful seed
        demoSeedService.seed(validOwnerEmail);

        // 2. Create another organization and a SERVICE in it
        Instant now = clock.instant();
        UUID otherOrgId = UUID.randomUUID();
        OrganizationEntity otherOrg = new OrganizationEntity(
            otherOrgId,
            "Outra Barbearia",
            "outra-barbearia-" + UUID.randomUUID().toString().substring(0, 8),
            null,
            null,
            "Rua Outra, 123",
            "+5511988881111",
            2,
            now,
            now
        );
        organizationRepository.saveAndFlush(otherOrg);

        // Create a foreign service belonging to otherOrg
        UUID foreignServiceId = UUID.randomUUID();
        ServiceEntity foreignService = new ServiceEntity(
            foreignServiceId,
            otherOrgId,
            "Corte Outra Org",
            "Serviço em outra organização",
            null,
            5000,
            "BRL",
            30,
            true,
            now,
            now
        );
        serviceRepository.saveAndFlush(foreignService);

        // 3. Inadvertently tag this foreign service with the demo SEED_TAG in seed_metadata
        seedMetadataRepository.saveAndFlush(
            new SeedMetadataEntity("SERVICE", foreignServiceId, DemoSeedService.SEED_TAG, now)
        );

        // 4. Attempt re-seed: MUST fail-closed because the tagged entity belongs to another organization
        assertThatThrownBy(() -> demoSeedService.seed(validOwnerEmail))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Metadado de SERVICE")
            .hasMessageContaining("aponta para serviço fora da organização demo");

        // 5. Verify demo organization data and foreign service were PRESERVED intact
        assertThat(bookingRepository.findAllByOrganizationId(DemoSeedService.DEMO_ORG_ID)).hasSize(150);
        assertThat(serviceRepository.existsById(foreignServiceId)).isTrue();
    }
}
