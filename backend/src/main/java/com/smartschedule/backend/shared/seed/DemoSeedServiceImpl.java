package com.smartschedule.backend.shared.seed;

import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceEntity;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DemoSeedServiceImpl implements DemoSeedService {

    private static final Logger log = LoggerFactory.getLogger(DemoSeedServiceImpl.class);

    // Fixed deterministic UUIDs for demo entities
    public static final UUID PROF1_USER_ID = UUID.fromString("00000000-0000-4000-a000-000000000101");
    public static final UUID PROF1_ID      = UUID.fromString("00000000-0000-4000-a000-000000000201");
    public static final UUID PROF2_USER_ID = UUID.fromString("00000000-0000-4000-a000-000000000102");
    public static final UUID PROF2_ID      = UUID.fromString("00000000-0000-4000-a000-000000000202");

    public static final UUID SERVICE_CORTE_ID  = UUID.fromString("00000000-0000-4000-a000-000000000301");
    public static final UUID SERVICE_BARBA_ID  = UUID.fromString("00000000-0000-4000-a000-000000000302");
    public static final UUID SERVICE_COMBO_ID  = UUID.fromString("00000000-0000-4000-a000-000000000303");

    public static final UUID DEMO_TIMEOFF_ID   = UUID.fromString("00000000-0000-4000-a000-000000003001");

    private final OrganizationRepository organizationRepository;
    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;
    private final ProfessionalRepository professionalRepository;
    private final ServiceRepository serviceRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final WorkingHourRepository workingHourRepository;
    private final TimeOffRepository timeOffRepository;
    private final BookingRepository bookingRepository;
    private final SeedMetadataRepository seedMetadataRepository;
    private final Clock clock;

    public DemoSeedServiceImpl(
        OrganizationRepository organizationRepository,
        UserRepository userRepository,
        MembershipRepository membershipRepository,
        ProfessionalRepository professionalRepository,
        ServiceRepository serviceRepository,
        ProfessionalServiceRepository professionalServiceRepository,
        WorkingHourRepository workingHourRepository,
        TimeOffRepository timeOffRepository,
        BookingRepository bookingRepository,
        SeedMetadataRepository seedMetadataRepository,
        Clock clock
    ) {
        this.organizationRepository = organizationRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.professionalRepository = professionalRepository;
        this.serviceRepository = serviceRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.workingHourRepository = workingHourRepository;
        this.timeOffRepository = timeOffRepository;
        this.bookingRepository = bookingRepository;
        this.seedMetadataRepository = seedMetadataRepository;
        this.clock = clock;
    }

    public static UUID compositeMembershipId(UUID orgId, UUID userId) {
        return UUID.nameUUIDFromBytes(("MEMBERSHIP:" + orgId + ":" + userId).getBytes(StandardCharsets.UTF_8));
    }

    public static UUID compositeProfServiceId(UUID profId, UUID serviceId) {
        return UUID.nameUUIDFromBytes(("PROF_SERVICE:" + profId + ":" + serviceId).getBytes(StandardCharsets.UTF_8));
    }

    public static UUID workingHourId(UUID profId, int dayOfWeek) {
        return UUID.nameUUIDFromBytes(("WORKING_HOUR:" + profId + ":" + dayOfWeek).getBytes(StandardCharsets.UTF_8));
    }

    public static UUID bookingId(int index) {
        return UUID.fromString(String.format("00000000-0000-4000-a000-00000000%04d", 1000 + index));
    }

    @Override
    @Transactional
    public void seed(String ownerEmail) {
        log.info("Starting Demo Seed execution for organization '{}'", DEMO_SLUG);

        // 1. Validate owner email and presence of authenticated identity
        if (ownerEmail == null || ownerEmail.trim().isEmpty()) {
            throw new BusinessRuleException(
                "Configuração 'smartschedule.seed.owner-email' é obrigatória para executar o Demo Seed."
            );
        }

        String normalizedEmail = ownerEmail.trim().toLowerCase();
        UserEntity realOwner = userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new BusinessRuleException(
                "Usuário proprietário '" + normalizedEmail + "' não encontrado em public.users. " +
                "Realize login prévio na aplicação com essa conta antes de executar o seed."
            ));

        if (realOwner.getAuthId() == null) {
            throw new BusinessRuleException(
                "Usuário '" + normalizedEmail + "' não possui identidade autenticada (auth_id é nulo). " +
                "Realize login prévio via Google OAuth antes de executar o seed."
            );
        }

        Instant now = clock.instant();

        // 2. Validate provenance of existing organization before any teardown
        validateAndTeardownExistingDemo(now);

        // 3. Create Demo Organization with clean commercial data
        OrganizationEntity org = new OrganizationEntity(
            DEMO_ORG_ID,
            "Barbearia Vintage",
            DEMO_SLUG,
            null,
            null,
            "Av. Paulista, 1000 - Bela Vista, São Paulo - SP",
            "+5511999998888",
            2,
            now,
            now
        );
        organizationRepository.saveAndFlush(org);
        recordProvenance("ORGANIZATION", DEMO_ORG_ID, now);

        // 4. Associate real authenticated user as OWNER
        MembershipEntity ownerMembership = new MembershipEntity(
            new MembershipId(DEMO_ORG_ID, realOwner.getId()),
            MemberRole.OWNER,
            true,
            now
        );
        membershipRepository.saveAndFlush(ownerMembership);
        recordProvenance("MEMBERSHIP", compositeMembershipId(DEMO_ORG_ID, realOwner.getId()), now);

        // 5. Ensure synthetic professionals exist (validated idempotent reuse)
        UserEntity prof1User = getOrCreateSyntheticUser(PROF1_USER_ID, "carlos.barbeiro@seed.smartschedule.local", "Carlos Eduardo", now);
        UserEntity prof2User = getOrCreateSyntheticUser(PROF2_USER_ID, "lucas.barbeiro@seed.smartschedule.local", "Lucas Mendes", now);

        membershipRepository.saveAndFlush(new MembershipEntity(new MembershipId(DEMO_ORG_ID, prof1User.getId()), MemberRole.COLLABORATOR, true, now));
        membershipRepository.saveAndFlush(new MembershipEntity(new MembershipId(DEMO_ORG_ID, prof2User.getId()), MemberRole.COLLABORATOR, true, now));
        recordProvenance("MEMBERSHIP", compositeMembershipId(DEMO_ORG_ID, prof1User.getId()), now);
        recordProvenance("MEMBERSHIP", compositeMembershipId(DEMO_ORG_ID, prof2User.getId()), now);

        ProfessionalEntity prof1 = new ProfessionalEntity(PROF1_ID, DEMO_ORG_ID, prof1User.getId(), "Especialista em barbas tradicionais e cortes clássicos.", true, now, now);
        ProfessionalEntity prof2 = new ProfessionalEntity(PROF2_ID, DEMO_ORG_ID, prof2User.getId(), "Especialista em cortes modernos e visagismo.", true, now, now);
        professionalRepository.saveAndFlush(prof1);
        professionalRepository.saveAndFlush(prof2);
        recordProvenance("PROFESSIONAL", PROF1_ID, now);
        recordProvenance("PROFESSIONAL", PROF2_ID, now);

        // 6. Create Services
        ServiceEntity sCorte = new ServiceEntity(SERVICE_CORTE_ID, DEMO_ORG_ID, "Corte Clássico", "Corte tradicional com tesoura e acabamento na navalha.", null, 5000, "BRL", 30, true, now, now);
        ServiceEntity sBarba = new ServiceEntity(SERVICE_BARBA_ID, DEMO_ORG_ID, "Barba Terapia", "Modelagem com toalha quente e óleos essenciais.", null, 4000, "BRL", 30, true, now, now);
        ServiceEntity sCombo = new ServiceEntity(SERVICE_COMBO_ID, DEMO_ORG_ID, "Combo Cabelo e Barba", "Experiência completa de corte e barba com alinhamento.", null, 8000, "BRL", 60, true, now, now);
        serviceRepository.saveAndFlush(sCorte);
        serviceRepository.saveAndFlush(sBarba);
        serviceRepository.saveAndFlush(sCombo);
        recordProvenance("SERVICE", SERVICE_CORTE_ID, now);
        recordProvenance("SERVICE", SERVICE_BARBA_ID, now);
        recordProvenance("SERVICE", SERVICE_COMBO_ID, now);

        // Link Services to Professionals
        saveProfessionalService(PROF1_ID, SERVICE_CORTE_ID, DEMO_ORG_ID, now);
        saveProfessionalService(PROF1_ID, SERVICE_BARBA_ID, DEMO_ORG_ID, now);
        saveProfessionalService(PROF1_ID, SERVICE_COMBO_ID, DEMO_ORG_ID, now);
        saveProfessionalService(PROF2_ID, SERVICE_CORTE_ID, DEMO_ORG_ID, now);
        saveProfessionalService(PROF2_ID, SERVICE_COMBO_ID, DEMO_ORG_ID, now);

        // 7. Create Working Hours (Monday to Saturday, 08:00 - 18:00)
        createWorkingHours(PROF1_ID, now);
        createWorkingHours(PROF2_ID, now);

        // 8. Create Time Off block (demo block next week)
        LocalDate todaySp = now.atZone(TimeConfig.DEFAULT_ZONE).toLocalDate();
        LocalDate nextWeekDay = findNextWorkingDay(todaySp.plusDays(4));
        Instant timeOffStart = nextWeekDay.atTime(12, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant timeOffEnd = nextWeekDay.atTime(14, 0).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        TimeOffEntity to = new TimeOffEntity(DEMO_TIMEOFF_ID, DEMO_ORG_ID, PROF1_ID, timeOffStart, timeOffEnd, "Almoço de equipe", now);
        timeOffRepository.saveAndFlush(to);
        recordProvenance("TIME_OFF", DEMO_TIMEOFF_ID, now);

        // 9. Prepare synthetic customers (10 customers, reused idempotently with provenance)
        List<UserEntity> customers = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            UUID cId = UUID.fromString(String.format("00000000-0000-4000-a000-0000000004%02d", i));
            String cEmail = String.format("cliente%02d.demo@seed.smartschedule.local", i);
            String cName = "Cliente Demo " + i;
            customers.add(getOrCreateSyntheticUser(cId, cEmail, cName, now));
        }

        // 10. Generate exactly 150 calibrated bookings
        generateCalibratedBookings(org.getId(), prof1, prof2, sCorte, sBarba, sCombo, customers, now);

        log.info("Demo Seed completed successfully for organization '{}' with exactly 150 bookings.", DEMO_SLUG);
    }

    private void saveProfessionalService(UUID profId, UUID serviceId, UUID orgId, Instant now) {
        professionalServiceRepository.saveAndFlush(new ProfessionalServiceEntity(profId, serviceId, orgId, now));
        recordProvenance("PROFESSIONAL_SERVICE", compositeProfServiceId(profId, serviceId), now);
    }

    private void validateAndTeardownExistingDemo(Instant now) {
        Optional<OrganizationEntity> existingBySlug = organizationRepository.findBySlug(DEMO_SLUG);
        if (existingBySlug.isEmpty()) {
            return;
        }

        OrganizationEntity existing = existingBySlug.get();

        // 1. Validate organization ID match
        if (!existing.getId().equals(DEMO_ORG_ID)) {
            throw new IllegalStateException(
                "Conflito de segurança: A organização com slug '" + DEMO_SLUG + "' possui ID diferente de DEMO_ORG_ID (" +
                existing.getId() + "). Teardown abortado para proteger dados alheios."
            );
        }

        // 2. Validate organization provenance
        boolean hasOrgProvenance = seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag(
            "ORGANIZATION", DEMO_ORG_ID, SEED_TAG
        );
        if (!hasOrgProvenance) {
            throw new IllegalStateException(
                "Conflito de segurança: A organização '" + DEMO_SLUG + "' não possui registro correspondente em seed_metadata. " +
                "Teardown abortado."
            );
        }

        // 3. Scan ALL child records and validate individual provenance BEFORE deleting anything
        List<BookingEntity> bookings = bookingRepository.findAllByOrganizationId(DEMO_ORG_ID);
        for (BookingEntity b : bookings) {
            if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("BOOKING", b.getId(), SEED_TAG)) {
                throw new IllegalStateException(
                    "Conflito de segurança: Booking '" + b.getId() + "' na organização demo não possui proveniência em seed_metadata. " +
                    "Operação abortada para proteger dados reais."
                );
            }
        }

        List<ServiceEntity> services = serviceRepository.findAllByOrganizationId(DEMO_ORG_ID);
        for (ServiceEntity s : services) {
            if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("SERVICE", s.getId(), SEED_TAG)) {
                throw new IllegalStateException(
                    "Conflito de segurança: Serviço '" + s.getId() + "' (" + s.getName() + ") não possui proveniência em seed_metadata. " +
                    "Operação abortada para proteger dados reais."
                );
            }
        }

        List<ProfessionalEntity> professionals = professionalRepository.findAllByOrganizationId(DEMO_ORG_ID);
        for (ProfessionalEntity p : professionals) {
            if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("PROFESSIONAL", p.getId(), SEED_TAG)) {
                throw new IllegalStateException(
                    "Conflito de segurança: Profissional '" + p.getId() + "' não possui proveniência em seed_metadata. " +
                    "Operação abortada para proteger dados reais."
                );
            }
        }

        List<MembershipEntity> memberships = membershipRepository.findAllByOrganizationId(DEMO_ORG_ID);
        for (MembershipEntity m : memberships) {
            UUID compId = compositeMembershipId(m.getOrganizationId(), m.getUserId());
            if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("MEMBERSHIP", compId, SEED_TAG)) {
                throw new IllegalStateException(
                    "Conflito de segurança: Membro '" + m.getUserId() + "' (role " + m.getRole() + ") não possui proveniência em seed_metadata. " +
                    "Operação abortada para proteger dados reais."
                );
            }
        }

        List<ProfessionalServiceEntity> profServices = professionalServiceRepository.findAllByOrganizationId(DEMO_ORG_ID);
        for (ProfessionalServiceEntity ps : profServices) {
            UUID compId = compositeProfServiceId(ps.getProfessionalId(), ps.getServiceId());
            if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("PROFESSIONAL_SERVICE", compId, SEED_TAG)) {
                throw new IllegalStateException(
                    "Conflito de segurança: Vínculo prof-serviço (" + ps.getProfessionalId() + ", " + ps.getServiceId() + ") não possui proveniência em seed_metadata. " +
                    "Operação abortada para proteger dados reais."
                );
            }
        }

        for (ProfessionalEntity p : professionals) {
            List<TimeOffEntity> timeOffs = timeOffRepository.findAllByOrganizationIdAndProfessionalId(DEMO_ORG_ID, p.getId());
            for (TimeOffEntity to : timeOffs) {
                if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("TIME_OFF", to.getId(), SEED_TAG)) {
                    throw new IllegalStateException(
                        "Conflito de segurança: TimeOff '" + to.getId() + "' não possui proveniência em seed_metadata. " +
                        "Operação abortada para proteger dados reais."
                    );
                }
            }
            List<WorkingHourEntity> whList = workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(p.getId());
            for (WorkingHourEntity wh : whList) {
                if (!seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag("WORKING_HOUR", wh.getId(), SEED_TAG)) {
                    throw new IllegalStateException(
                        "Conflito de segurança: WorkingHour '" + wh.getId() + "' não possui proveniência em seed_metadata. " +
                        "Operação abortada para proteger dados reais."
                    );
                }
            }
        }

        // 4. Bidirectional Preflight: Verify that ALL seed_metadata entries with SEED_TAG
        // point to existing entities belonging strictly to DEMO_ORG_ID.
        // If an orphan metadata or a foreign organization entity is found, ABORT immediately.
        validateAllSeedMetadataEntries();

        log.info("All existing child records and seed metadata verified with valid bidirectional provenance. Performing safe teardown and metadata cleanup.");

        // 5. Safe ordered deletion of verified entities and their metadata
        for (BookingEntity b : bookings) {
            deleteMetadata("BOOKING", b.getId());
        }
        bookingRepository.deleteAll(bookings);

        for (ProfessionalEntity p : professionals) {
            List<TimeOffEntity> toList = timeOffRepository.findAllByOrganizationIdAndProfessionalId(DEMO_ORG_ID, p.getId());
            for (TimeOffEntity to : toList) {
                deleteMetadata("TIME_OFF", to.getId());
            }
            timeOffRepository.deleteAll(toList);

            List<WorkingHourEntity> whList = workingHourRepository.findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(p.getId());
            for (WorkingHourEntity wh : whList) {
                deleteMetadata("WORKING_HOUR", wh.getId());
            }
            workingHourRepository.deleteAll(whList);
        }

        for (ProfessionalServiceEntity ps : profServices) {
            deleteMetadata("PROFESSIONAL_SERVICE", compositeProfServiceId(ps.getProfessionalId(), ps.getServiceId()));
        }
        professionalServiceRepository.deleteAll(profServices);

        for (ServiceEntity s : services) {
            deleteMetadata("SERVICE", s.getId());
        }
        serviceRepository.deleteAll(services);

        for (ProfessionalEntity p : professionals) {
            deleteMetadata("PROFESSIONAL", p.getId());
        }
        professionalRepository.deleteAll(professionals);

        for (MembershipEntity m : memberships) {
            deleteMetadata("MEMBERSHIP", compositeMembershipId(m.getOrganizationId(), m.getUserId()));
        }
        membershipRepository.deleteAll(memberships);

        deleteMetadata("ORGANIZATION", DEMO_ORG_ID);
        organizationRepository.delete(existing);
    }

    private void validateAllSeedMetadataEntries() {
        List<SeedMetadataEntity> allDemoMetadata = seedMetadataRepository.findAllBySeedTag(SEED_TAG);
        for (SeedMetadataEntity meta : allDemoMetadata) {
            String type = meta.getId().getEntityType();
            UUID id = meta.getId().getEntityId();

            switch (type) {
                case "ORGANIZATION" -> {
                    Optional<OrganizationEntity> orgOpt = organizationRepository.findById(id);
                    if (orgOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de ORGANIZATION '" + id + "' aponta para entidade inexistente. Teardown cancelado."
                        );
                    }
                    if (!id.equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de ORGANIZATION '" + id + "' aponta para organização diferente da demo. Teardown cancelado."
                        );
                    }
                }
                case "BOOKING" -> {
                    Optional<BookingEntity> bOpt = bookingRepository.findById(id);
                    if (bOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de BOOKING '" + id + "' aponta para entidade inexistente (órfão). Teardown cancelado."
                        );
                    }
                    if (!bOpt.get().getOrganizationId().equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de BOOKING '" + id + "' aponta para entidade fora da organização demo (" +
                            bOpt.get().getOrganizationId() + "). Teardown cancelado."
                        );
                    }
                }
                case "SERVICE" -> {
                    Optional<ServiceEntity> sOpt = serviceRepository.findById(id);
                    if (sOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de SERVICE '" + id + "' aponta para entidade inexistente (órfão). Teardown cancelado."
                        );
                    }
                    if (!sOpt.get().getOrganizationId().equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de SERVICE '" + id + "' aponta para serviço fora da organização demo (" +
                            sOpt.get().getOrganizationId() + "). Teardown cancelado."
                        );
                    }
                }
                case "PROFESSIONAL" -> {
                    Optional<ProfessionalEntity> pOpt = professionalRepository.findById(id);
                    if (pOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de PROFESSIONAL '" + id + "' aponta para entidade inexistente (órfão). Teardown cancelado."
                        );
                    }
                    if (!pOpt.get().getOrganizationId().equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de PROFESSIONAL '" + id + "' aponta para profissional fora da organização demo (" +
                            pOpt.get().getOrganizationId() + "). Teardown cancelado."
                        );
                    }
                }
                case "MEMBERSHIP" -> {
                    // For composite membership ID, verify that it matches an active membership in DEMO_ORG_ID
                    List<MembershipEntity> memberships = membershipRepository.findAllByOrganizationId(DEMO_ORG_ID);
                    boolean found = memberships.stream()
                        .anyMatch(m -> compositeMembershipId(m.getOrganizationId(), m.getUserId()).equals(id));
                    if (!found) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de MEMBERSHIP '" + id + "' aponta para membership inexistente ou fora da organização demo. Teardown cancelado."
                        );
                    }
                }
                case "PROFESSIONAL_SERVICE" -> {
                    List<ProfessionalServiceEntity> profServices = professionalServiceRepository.findAllByOrganizationId(DEMO_ORG_ID);
                    boolean found = profServices.stream()
                        .anyMatch(ps -> compositeProfServiceId(ps.getProfessionalId(), ps.getServiceId()).equals(id));
                    if (!found) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de PROFESSIONAL_SERVICE '" + id + "' aponta para vínculo inexistente ou fora da organização demo. Teardown cancelado."
                        );
                    }
                }
                case "TIME_OFF" -> {
                    Optional<TimeOffEntity> toOpt = timeOffRepository.findById(id);
                    if (toOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de TIME_OFF '" + id + "' aponta para entidade inexistente (órfão). Teardown cancelado."
                        );
                    }
                    if (!toOpt.get().getOrganizationId().equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de TIME_OFF '" + id + "' aponta para time_off fora da organização demo (" +
                            toOpt.get().getOrganizationId() + "). Teardown cancelado."
                        );
                    }
                }
                case "WORKING_HOUR" -> {
                    Optional<WorkingHourEntity> whOpt = workingHourRepository.findById(id);
                    if (whOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de WORKING_HOUR '" + id + "' aponta para entidade inexistente (órfão). Teardown cancelado."
                        );
                    }
                    // Validate that working_hour belongs to a professional of DEMO_ORG_ID
                    Optional<ProfessionalEntity> profOpt = professionalRepository.findById(whOpt.get().getProfessionalId());
                    if (profOpt.isEmpty() || !profOpt.get().getOrganizationId().equals(DEMO_ORG_ID)) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de WORKING_HOUR '" + id + "' aponta para horário de profissional fora da organização demo. Teardown cancelado."
                        );
                    }
                }
                case "USER" -> {
                    // Synthetic user metadata: must point to an existing user
                    Optional<UserEntity> uOpt = userRepository.findById(id);
                    if (uOpt.isEmpty()) {
                        throw new IllegalStateException(
                            "Conflito de segurança: Metadado de USER '" + id + "' aponta para usuário inexistente (órfão). Teardown cancelado."
                        );
                    }
                }
                default -> throw new IllegalStateException(
                    "Conflito de segurança: Metadado com tipo não reconhecido '" + type + "' (ID: " + id + "). Teardown cancelado."
                );
            }
        }
    }

    private void deleteMetadata(String entityType, UUID entityId) {
        seedMetadataRepository.deleteById(new SeedMetadataId(entityType, entityId));
    }

    private UserEntity getOrCreateSyntheticUser(UUID userId, String email, String name, Instant now) {
        Optional<UserEntity> byId = userRepository.findById(userId);
        if (byId.isPresent()) {
            UserEntity user = byId.get();
            validateUserSeedProvenance(user);
            return user;
        }

        Optional<UserEntity> byEmail = userRepository.findByEmail(email);
        if (byEmail.isPresent()) {
            UserEntity user = byEmail.get();
            validateUserSeedProvenance(user);
            return user;
        }

        UserEntity user = new UserEntity(
            userId,
            null, // auth_id IS NULL for synthetic users
            email,
            name,
            null,
            "+551198888" + email.substring(email.length() - 8).replaceAll("\\D", "0"),
            now,
            now
        );
        user = userRepository.saveAndFlush(user);
        recordProvenance("USER", userId, now);
        return user;
    }

    private void validateUserSeedProvenance(UserEntity user) {
        boolean hasProvenance = seedMetadataRepository.existsByIdEntityTypeAndIdEntityIdAndSeedTag(
            "USER", user.getId(), SEED_TAG
        );
        if (!hasProvenance) {
            throw new IllegalStateException(
                "Conflito de segurança: Usuário existente '" + user.getEmail() + "' (" + user.getId() +
                ") coincide com identificador de usuário sintético do seed mas não possui proveniência em seed_metadata. " +
                "Execução abortada para proteger conta externa."
            );
        }
    }

    private void recordProvenance(String entityType, UUID entityId, Instant now) {
        if (!seedMetadataRepository.existsById(new SeedMetadataId(entityType, entityId))) {
            seedMetadataRepository.save(new SeedMetadataEntity(entityType, entityId, SEED_TAG, now));
        }
    }

    private void createWorkingHours(UUID professionalId, Instant now) {
        // Monday (1) to Saturday (6): 08:00 - 18:00
        for (int day = 1; day <= 6; day++) {
            UUID whId = workingHourId(professionalId, day);
            WorkingHourEntity wh = new WorkingHourEntity(
                whId,
                professionalId,
                day,
                LocalTime.of(8, 0),
                LocalTime.of(18, 0),
                now
            );
            workingHourRepository.saveAndFlush(wh);
            recordProvenance("WORKING_HOUR", whId, now);
        }
    }

    private LocalDate findPreviousWorkingDay(LocalDate date) {
        LocalDate current = date;
        while (current.getDayOfWeek() == DayOfWeek.SUNDAY) {
            current = current.minusDays(1);
        }
        return current;
    }

    private LocalDate findNextWorkingDay(LocalDate date) {
        LocalDate current = date;
        while (current.getDayOfWeek() == DayOfWeek.SUNDAY) {
            current = current.plusDays(1);
        }
        return current;
    }

    private void generateCalibratedBookings(
        UUID orgId,
        ProfessionalEntity prof1,
        ProfessionalEntity prof2,
        ServiceEntity sCorte,
        ServiceEntity sBarba,
        ServiceEntity sCombo,
        List<UserEntity> customers,
        Instant now
    ) {
        ZonedDateTime nowSp = now.atZone(TimeConfig.DEFAULT_ZONE);
        LocalDate today = nowSp.toLocalDate();
        LocalTime currentTime = nowSp.toLocalTime();

        List<BookingEntity> bookingsToSave = new ArrayList<>(150);
        int bookingIndex = 1;
        int custIdx = 0;

        // ─────────────────────────────────────────────────────────────────────────────
        // 1. Passado Remoto: Últimos 29 a 2 dias (100 COMPLETED, 12 NO_SHOW, 8 CANCELED)
        // ─────────────────────────────────────────────────────────────────────────────
        int completedCreated = 0;
        int noShowCreated = 0;
        int canceledCreated = 0;

        for (int dayOffset = 29; dayOffset >= 2; dayOffset--) {
            LocalDate date = today.minusDays(dayOffset);
            if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }

            // Slot 1: Prof1 09:00 - 09:30 (Corte)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(9, 0), BookingStatus.COMPLETED, now));
                completedCreated++;
            }
            // Slot 2: Prof1 10:00 - 10:30 (Barba)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), date, LocalTime.of(10, 0), BookingStatus.COMPLETED, now));
                completedCreated++;
            }
            // Slot 3: Prof1 11:00 - 11:30 (Corte)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(11, 0), BookingStatus.COMPLETED, now));
                completedCreated++;
            }
            // Slot 4: Prof1 15:00 - 15:30 (Corte)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(15, 0), BookingStatus.COMPLETED, now));
                completedCreated++;
            }

            // Slot 5: Prof2 09:00 - 10:00 (Combo)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), date, LocalTime.of(9, 0), BookingStatus.COMPLETED, now));
                completedCreated++;
            }
            // Slot 6: Prof2 10:30 - 11:00 (Corte)
            if (completedCreated < 100) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(10, 30), BookingStatus.COMPLETED, now));
                completedCreated++;
            }

            // Slot 7: Prof1 14:00 - 14:30 (NO_SHOW)
            if (noShowCreated < 12) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(14, 0), BookingStatus.NO_SHOW, now));
                noShowCreated++;
            }

            // Slot 8: Prof2 14:00 - 14:30 (CANCELED)
            if (canceledCreated < 8) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sBarba, customers.get(custIdx++ % customers.size()), date, LocalTime.of(14, 0), BookingStatus.CANCELED, now));
                canceledCreated++;
            }
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 2. Transição Temporal: 3 COMPLETED, 1 NO_SHOW, 1 PENDENTE, 3 CONFIRMED
        //    Adaptada ao relógio para jamais violar [08:00, 18:00) ou horários futuros/passados
        // ─────────────────────────────────────────────────────────────────────────────
        boolean isSunday = (today.getDayOfWeek() == DayOfWeek.SUNDAY);
        boolean isDuringBusinessHours = (!isSunday && !currentTime.isBefore(LocalTime.of(11, 30)) && !currentTime.isAfter(LocalTime.of(16, 30)));

        LocalDate recentPastDay = findPreviousWorkingDay(today.minusDays(1));
        LocalDate nextWorkDay = findNextWorkingDay(today.plusDays(1));

        if (isDuringBusinessHours) {
            // Horário ideal de expediente: agendamentos passados hoje de manhã, pendente às 10:30, futuros hoje à tarde
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), today, LocalTime.of(8, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), today, LocalTime.of(8, 30), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), today, LocalTime.of(9, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sBarba, customers.get(custIdx++ % customers.size()), today, LocalTime.of(10, 0), BookingStatus.NO_SHOW, now));

            // 1 Pendente de finalização: start 10:30, end 11:00 (garantido end_time < now)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), today, LocalTime.of(10, 30), BookingStatus.CONFIRMED, now));

            // 3 Futuros hoje à tarde (garantido start_time > now e end_time <= 18:00)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), today, LocalTime.of(16, 30), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), today, LocalTime.of(17, 0), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), today, LocalTime.of(17, 0), BookingStatus.CONFIRMED, now));
        } else if (!isSunday && currentTime.isBefore(LocalTime.of(11, 30))) {
            // Execução próxima à abertura (manhã cedo): passados e pendente em recentPastDay, futuros hoje à tarde
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), recentPastDay, LocalTime.of(14, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), recentPastDay, LocalTime.of(14, 30), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), recentPastDay, LocalTime.of(15, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sBarba, customers.get(custIdx++ % customers.size()), recentPastDay, LocalTime.of(16, 0), BookingStatus.NO_SHOW, now));

            // 1 Pendente em recentPastDay (garantido end_time < now)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), recentPastDay, LocalTime.of(17, 0), BookingStatus.CONFIRMED, now));

            // 3 Futuros hoje à tarde (garantido start_time > now)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), today, LocalTime.of(14, 0), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), today, LocalTime.of(14, 30), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), today, LocalTime.of(15, 0), BookingStatus.CONFIRMED, now));
        } else {
            // Execução próxima ao fechamento (após 16:30), à noite ou no domingo
            // Passados e pendente alocados em dia útil válido (hoje se dia útil ou recentPastDay se domingo)
            LocalDate pastTarget = isSunday ? recentPastDay : today;
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), pastTarget, LocalTime.of(8, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), pastTarget, LocalTime.of(8, 30), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), pastTarget, LocalTime.of(9, 0), BookingStatus.COMPLETED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sBarba, customers.get(custIdx++ % customers.size()), pastTarget, LocalTime.of(10, 0), BookingStatus.NO_SHOW, now));

            // 1 Pendente de finalização (garantido end_time < now)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), pastTarget, LocalTime.of(10, 30), BookingStatus.CONFIRMED, now));

            // 3 Futuros alocados em nextWorkDay (garantido start_time > now e dentro de 08:00 - 18:00)
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), nextWorkDay, LocalTime.of(8, 0), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), nextWorkDay, LocalTime.of(8, 30), BookingStatus.CONFIRMED, now));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), nextWorkDay, LocalTime.of(9, 0), BookingStatus.CONFIRMED, now));
        }

        // ─────────────────────────────────────────────────────────────────────────────
        // 3. Próximos Dias: 22 agendamentos CONFIRMED (distribuídos a partir de dayOffset = 3)
        // ─────────────────────────────────────────────────────────────────────────────
        int futureCreated = 0;
        for (int dayOffset = 3; dayOffset <= 9 && futureCreated < 22; dayOffset++) {
            LocalDate date = today.plusDays(dayOffset);
            if (date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }

            if (futureCreated < 22) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(9, 0), BookingStatus.CONFIRMED, now));
                futureCreated++;
            }
            if (futureCreated < 22) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sBarba, customers.get(custIdx++ % customers.size()), date, LocalTime.of(10, 30), BookingStatus.CONFIRMED, now));
                futureCreated++;
            }
            if (futureCreated < 22) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCombo, customers.get(custIdx++ % customers.size()), date, LocalTime.of(9, 30), BookingStatus.CONFIRMED, now));
                futureCreated++;
            }
            if (futureCreated < 22) {
                bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof2.getId(), sCorte, customers.get(custIdx++ % customers.size()), date, LocalTime.of(14, 0), BookingStatus.CONFIRMED, now));
                futureCreated++;
            }
        }

        while (futureCreated < 22) {
            LocalDate d = findNextWorkingDay(today.plusDays(futureCreated % 5 + 4));
            bookingsToSave.add(buildDeterministicBooking(bookingIndex++, orgId, prof1.getId(), sCorte, customers.get(custIdx++ % customers.size()), d, LocalTime.of(15, 0), BookingStatus.CONFIRMED, now));
            futureCreated++;
        }

        // Validate exact total count: 120 + 8 + 22 = 150
        if (bookingsToSave.size() != 150) {
            throw new IllegalStateException("Calibração de agendamentos incorreta. Esperado: 150, gerado: " + bookingsToSave.size());
        }

        bookingRepository.saveAllAndFlush(bookingsToSave);
        for (BookingEntity b : bookingsToSave) {
            recordProvenance("BOOKING", b.getId(), now);
        }
    }

    private BookingEntity buildDeterministicBooking(
        int index,
        UUID orgId,
        UUID profId,
        ServiceEntity service,
        UserEntity customer,
        LocalDate date,
        LocalTime time,
        BookingStatus status,
        Instant now
    ) {
        Instant start = date.atTime(time).atZone(TimeConfig.DEFAULT_ZONE).toInstant();
        Instant end = start.plusSeconds(service.getDurationMinutes() * 60L);
        UUID bId = bookingId(index);

        return new BookingEntity(
            bId,
            orgId,
            profId,
            service.getId(),
            customer.getId(),
            start,
            end,
            service.getPriceCents(),
            service.getName(),
            service.getDurationMinutes(),
            status,
            status == BookingStatus.CANCELED ? start : null,
            null,
            now,
            now
        );
    }
}
