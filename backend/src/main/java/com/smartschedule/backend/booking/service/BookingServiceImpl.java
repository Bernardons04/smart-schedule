package com.smartschedule.backend.booking.service;

import com.smartschedule.backend.booking.dto.BookingAdminResponse;
import com.smartschedule.backend.booking.dto.BookingResponse;
import com.smartschedule.backend.booking.dto.CreateBookingRequest;
import com.smartschedule.backend.booking.dto.CustomerBookingResponse;
import com.smartschedule.backend.booking.dto.UpdateBookingStatusRequest;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.entity.TimeOffEntity;
import com.smartschedule.backend.booking.exception.BookingConflictException;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceId;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import jakarta.persistence.criteria.Predicate;
import org.postgresql.util.PSQLException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingServiceImpl implements BookingService {

    private static final Set<BookingStatus> OCCUPIED_STATUSES = Set.of(
        BookingStatus.CONFIRMED,
        BookingStatus.COMPLETED,
        BookingStatus.NO_SHOW
    );

    // E.164 phone format pattern: +[1-9] followed by 1 to 14 digits
    private static final Pattern E164_PATTERN = Pattern.compile("^\\+[1-9]\\d{1,14}$");

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipRepository membershipRepository;
    private final ServiceRepository serviceRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final WorkingHourRepository workingHourRepository;
    private final TimeOffRepository timeOffRepository;
    private final MembershipGuard membershipGuard;
    private final Clock clock;

    public BookingServiceImpl(
        BookingRepository bookingRepository,
        UserRepository userRepository,
        OrganizationRepository organizationRepository,
        ProfessionalRepository professionalRepository,
        MembershipRepository membershipRepository,
        ServiceRepository serviceRepository,
        ProfessionalServiceRepository professionalServiceRepository,
        WorkingHourRepository workingHourRepository,
        TimeOffRepository timeOffRepository,
        MembershipGuard membershipGuard,
        Clock clock
    ) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.professionalRepository = professionalRepository;
        this.membershipRepository = membershipRepository;
        this.serviceRepository = serviceRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.workingHourRepository = workingHourRepository;
        this.timeOffRepository = timeOffRepository;
        this.membershipGuard = membershipGuard;
        this.clock = clock;
    }

    @Override
    @Transactional
    public BookingResponse createBooking(UUID authId, UUID organizationId, CreateBookingRequest request) {
        Instant now = clock.instant();

        // 1. Identify Authenticated User (Customer)
        UserEntity customer = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer user not found"));

        // 2. Atomic phone handling with persistence context consistency
        handleCustomerPhone(customer, request.customerPhone(), now);

        // 3. Validate Organization exists
        OrganizationEntity org = organizationRepository.findById(organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // 4. Acquire tenant-scoped pessimistic lock on the Professional
        // Shared lock strategy with createTimeOff avoiding circular wait
        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationIdForUpdate(request.professionalId(), organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (!prof.isActive()) {
            throw new BusinessRuleException("Professional is not active");
        }

        // 5. Validate Membership is active
        MembershipEntity membership = membershipRepository.findActiveMembership(organizationId, prof.getUserId())
            .orElseThrow(() -> new BusinessRuleException("Professional's membership is not active in this organization"));

        // 6. Validate Service belongs to organization and is active
        ServiceEntity service = serviceRepository.findByIdAndOrganizationId(request.serviceId(), organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Service not found"));

        if (!Boolean.TRUE.equals(service.getIsActive())) {
            throw new BusinessRuleException("Service is not active");
        }

        // 7. Validate Professional offers Service
        boolean isAssociated = professionalServiceRepository.existsById(
            new ProfessionalServiceId(request.professionalId(), request.serviceId())
        );
        if (!isAssociated) {
            throw new BusinessRuleException("Professional does not offer this service");
        }

        // 8. Validate Temporal Rules: Future start time & 30-minute slot alignment
        Instant startTime = request.startTime();
        if (!startTime.isAfter(now)) {
            throw new BusinessRuleException("O horário de agendamento deve ser estritamente no futuro");
        }

        ZoneId zone = TimeConfig.DEFAULT_ZONE;
        ZonedDateTime startZoned = startTime.atZone(zone);
        LocalTime requestedStart = startZoned.toLocalTime();
        int dayOfWeekIso = startZoned.getDayOfWeek().getValue();

        int durationMinutes = service.getDurationMinutes();
        Instant endTime = startTime.plus(Duration.ofMinutes(durationMinutes));
        LocalTime requestedEnd = requestedStart.plusMinutes(durationMinutes);

        // Fetch professional working hours for this ISO day
        List<WorkingHourEntity> workingHours = workingHourRepository
            .findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(request.professionalId())
            .stream()
            .filter(w -> w.getDayOfWeek() == dayOfWeekIso)
            .toList();

        if (workingHours.isEmpty()) {
            throw new BusinessRuleException("Profissional não possui expediente no dia selecionado");
        }

        // Find the shift containing requestedStart
        WorkingHourEntity matchingShift = workingHours.stream()
            .filter(w -> !requestedStart.isBefore(w.getStartTime()) && requestedStart.isBefore(w.getEndTime()))
            .findFirst()
            .orElseThrow(() -> new BusinessRuleException("Horário fora do expediente de trabalho do profissional"));

        // Enforce strict 30-minute slot alignment from shift start
        long minutesFromShiftStart = Duration.between(matchingShift.getStartTime(), requestedStart).toMinutes();
        if (minutesFromShiftStart % 30 != 0) {
            throw new BusinessRuleException("Horário de início inválido: os agendamentos devem iniciar em intervalos de 30 minutos a partir do início do turno");
        }

        // Enforce shift end boundary
        if (requestedEnd.isBefore(requestedStart) || requestedEnd.isAfter(matchingShift.getEndTime())) {
            throw new BusinessRuleException("Duração do serviço ultrapassa o horário de término do expediente");
        }

        // 9. Pre-validation of conflicts under pessimistic lock
        List<TimeOffEntity> conflictingTimeOffs = timeOffRepository.findConflictingTimeOffs(
            organizationId, request.professionalId(), startTime, endTime
        );
        if (!conflictingTimeOffs.isEmpty()) {
            throw new BookingConflictException("O horário selecionado está bloqueado por indisponibilidade do profissional");
        }

        List<BookingEntity> conflictingBookings = bookingRepository.findOccupiedBookingsIntersecting(
            organizationId, request.professionalId(), OCCUPIED_STATUSES, startTime, endTime
        );
        if (!conflictingBookings.isEmpty()) {
            throw new BookingConflictException("O horário selecionado acabou de ser preenchido por outro agendamento");
        }

        // 10. Persist Booking with immutable snapshots
        BookingEntity booking = new BookingEntity(
            UUID.randomUUID(),
            organizationId,
            request.professionalId(),
            request.serviceId(),
            customer.getId(),
            startTime,
            endTime,
            service.getPriceCents(),
            service.getName(),
            service.getDurationMinutes(),
            BookingStatus.CONFIRMED,
            null,
            null,
            now,
            now
        );

        try {
            bookingRepository.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            handleConstraintViolation(ex);
        }

        return new BookingResponse(
            booking.getId(),
            booking.getOrganizationId(),
            booking.getProfessionalId(),
            booking.getServiceId(),
            booking.getCustomerUserId(),
            booking.getStartTime(),
            booking.getEndTime(),
            booking.getPriceCentsSnapshot(),
            booking.getServiceNameSnapshot(),
            booking.getDurationMinutesSnapshot(),
            booking.getStatus(),
            booking.getCreatedAt()
        );
    }

    private void handleCustomerPhone(UserEntity customer, String customerPhone, Instant now) {
        String existingPhone = customer.getPhone();
        if (existingPhone != null && !existingPhone.trim().isEmpty()) {
            // Already has phone, strictly preserve existing value
            return;
        }

        // Phone is absent, customerPhone is required
        if (customerPhone == null || customerPhone.trim().isEmpty()) {
            throw new BusinessRuleException("Telefone para contato é obrigatório");
        }

        String trimmedPhone = customerPhone.trim();
        if (!E164_PATTERN.matcher(trimmedPhone).matches()) {
            throw new BusinessRuleException("Formato de telefone inválido. Utilize o formato E.164 (ex: +5511999999999)");
        }

        // Conditional atomic update
        int updated = userRepository.updatePhoneIfNull(customer.getId(), trimmedPhone, now);
        if (updated > 0) {
            customer.setPhone(trimmedPhone);
        } else {
            // Another concurrent request saved a phone first, re-read and preserve it
            userRepository.findById(customer.getId()).ifPresent(reloaded -> {
                customer.setPhone(reloaded.getPhone());
            });
        }
    }

    private void handleConstraintViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof PSQLException psqlEx) {
                if ("23P01".equals(psqlEx.getSQLState())) {
                    throw new BookingConflictException("O horário selecionado acabou de ser preenchido por outro agendamento. Por favor, selecione outro horário.");
                }
            }
            cause = cause.getCause();
        }
        throw ex;
    }

    // ─── Lifecycle: Status update (COMPLETED / NO_SHOW) ─────────────────────────

    @Override
    @Transactional
    public BookingResponse updateStatus(UUID authId, UUID organizationId, UUID bookingId, UpdateBookingStatusRequest request) {
        Instant now = clock.instant();
        MembershipEntity caller = membershipGuard.requireActiveMember(organizationId, authId);

        // Only COMPLETED and NO_SHOW accepted here
        if (request.status() == BookingStatus.CONFIRMED || request.status() == BookingStatus.CANCELED) {
            throw new BusinessRuleException("Transição de status inválida. Use o endpoint de cancelamento para cancelar.");
        }

        BookingEntity booking = bookingRepository.findByIdAndOrganizationIdForUpdate(bookingId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        // Reject terminal states
        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("Agendamento em estado terminal não pode ser alterado.");
        }

        // Authorization: OWNER or the responsible COLLABORATOR
        authorizeStaffForBooking(caller, booking, organizationId);

        if (request.status() == BookingStatus.COMPLETED) {
            if (now.isBefore(booking.getEndTime())) {
                throw new BusinessRuleException("Agendamento só pode ser concluído após o horário de término.");
            }
        } else if (request.status() == BookingStatus.NO_SHOW) {
            if (now.isBefore(booking.getStartTime())) {
                throw new BusinessRuleException("Ausência só pode ser registrada após o horário de início.");
            }
        }

        booking.setStatus(request.status());
        booking.setUpdatedAt(now);
        bookingRepository.saveAndFlush(booking);

        return toBookingResponse(booking);
    }

    // ─── Lifecycle: Administrative cancellation ───────────────────────────────────

    @Override
    @Transactional
    public BookingResponse cancelByStaff(UUID authId, UUID organizationId, UUID bookingId) {
        Instant now = clock.instant();
        MembershipEntity caller = membershipGuard.requireActiveMember(organizationId, authId);

        BookingEntity booking = bookingRepository.findByIdAndOrganizationIdForUpdate(bookingId, organizationId)
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("Agendamento em estado terminal não pode ser alterado.");
        }

        authorizeStaffForBooking(caller, booking, organizationId);

        UserEntity staffUser = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("Staff user not found"));

        booking.setStatus(BookingStatus.CANCELED);
        booking.setCanceledAt(now);
        booking.setCanceledByUserId(staffUser.getId());
        booking.setUpdatedAt(now);
        bookingRepository.saveAndFlush(booking);

        return toBookingResponse(booking);
    }

    // ─── Lifecycle: Customer cancellation ─────────────────────────────────────────

    @Override
    @Transactional
    public BookingResponse cancelByCustomer(UUID authId, UUID bookingId) {
        Instant now = clock.instant();
        UserEntity customer = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer user not found"));

        // Find booking scoped to this customer only (no orgId — multi-org search)
        BookingEntity booking = bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customer.getId())
            .stream()
            .filter(b -> b.getId().equals(bookingId))
            .findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("Agendamento em estado terminal não pode ser alterado.");
        }

        OrganizationEntity org = organizationRepository.findById(booking.getOrganizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // Exact deadline rule: cancellation allowed if now <= startTime - noticeHours
        Instant deadline = booking.getStartTime().minus(Duration.ofHours(org.getCancellationNoticeHours()));
        if (now.isAfter(deadline)) {
            throw new BusinessRuleException("O prazo limite para cancelamento deste agendamento expirou.");
        }

        // Acquire pessimistic lock now that we know the booking and org
        BookingEntity lockedBooking = bookingRepository.findByIdAndOrganizationIdForUpdate(bookingId, booking.getOrganizationId())
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        // Re-check state after lock (could have changed concurrently)
        if (lockedBooking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessRuleException("Agendamento em estado terminal não pode ser alterado.");
        }

        lockedBooking.setStatus(BookingStatus.CANCELED);
        lockedBooking.setCanceledAt(now);
        lockedBooking.setCanceledByUserId(customer.getId());
        lockedBooking.setUpdatedAt(now);
        bookingRepository.saveAndFlush(lockedBooking);

        return toBookingResponse(lockedBooking);
    }

    // ─── Administrative listing ───────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<BookingAdminResponse> getOrganizationBookings(UUID authId, UUID organizationId,
                                                              UUID requestedProfessionalId,
                                                              BookingStatus status,
                                                              LocalDate startDate,
                                                              LocalDate endDate) {
        Instant now = clock.instant();
        MembershipEntity caller = membershipGuard.requireActiveMember(organizationId, authId);

        UserEntity callerUser = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        UUID effectiveProfessionalId;
        boolean callerIsOwner = caller.getRole() == MemberRole.OWNER;

        if (callerIsOwner) {
            effectiveProfessionalId = requestedProfessionalId; // null = all professionals
        } else {
            // COLLABORATOR: find own professional profile
            ProfessionalEntity ownProf = professionalRepository.findByOrganizationIdAndUserId(organizationId, callerUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

            if (requestedProfessionalId != null && !requestedProfessionalId.equals(ownProf.getId())) {
                throw new ResourceNotFoundException("Professional not found");
            }
            effectiveProfessionalId = ownProf.getId();
        }

        // Convert LocalDate to Instant range using America/Sao_Paulo
        Instant rangeStart = startDate != null
            ? startDate.atStartOfDay(TimeConfig.DEFAULT_ZONE).toInstant() : null;
        Instant rangeEnd = endDate != null
            ? endDate.plusDays(1).atStartOfDay(TimeConfig.DEFAULT_ZONE).toInstant() : null;

        Specification<BookingEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("organizationId"), organizationId));

            if (effectiveProfessionalId != null) {
                predicates.add(cb.equal(root.get("professionalId"), effectiveProfessionalId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (rangeStart != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startTime"), rangeStart));
            }
            if (rangeEnd != null) {
                predicates.add(cb.lessThan(root.get("startTime"), rangeEnd));
            }

            if (query != null) {
                query.orderBy(cb.asc(root.get("startTime")));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<BookingEntity> bookings = bookingRepository.findAll(spec);

        // Collect user IDs to batch-load customers and professionals
        Set<UUID> customerIds = bookings.stream().map(BookingEntity::getCustomerUserId).collect(Collectors.toSet());
        Set<UUID> profIds = bookings.stream().map(BookingEntity::getProfessionalId).collect(Collectors.toSet());

        Map<UUID, UserEntity> customerMap = userRepository.findAllById(customerIds)
            .stream().collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        Map<UUID, ProfessionalEntity> profMap = professionalRepository.findAllById(profIds)
            .stream().collect(Collectors.toMap(ProfessionalEntity::getId, Function.identity()));

        Map<UUID, UserEntity> profUserMap = profMap.values().stream()
            .collect(Collectors.toMap(
                ProfessionalEntity::getId,
                p -> userRepository.findById(p.getUserId()).orElseThrow()
            ));

        return bookings.stream().map(b -> {
            UserEntity customer = customerMap.get(b.getCustomerUserId());
            ProfessionalEntity prof = profMap.get(b.getProfessionalId());
            UserEntity profUser = profUserMap.get(b.getProfessionalId());

            // Privacy: phone only visible to OWNER or the booking's own COLLABORATOR
            String customerPhone = (callerIsOwner || (prof != null && prof.getUserId().equals(callerUser.getId())))
                ? (customer != null ? customer.getPhone() : null)
                : null;

            boolean pendingCompletion = b.getStatus() == BookingStatus.CONFIRMED && now.isAfter(b.getEndTime());

            return new BookingAdminResponse(
                b.getId(),
                b.getOrganizationId(),
                b.getProfessionalId(),
                profUser != null ? profUser.getName() : null,
                b.getServiceId(),
                b.getServiceNameSnapshot(),
                b.getPriceCentsSnapshot(),
                b.getDurationMinutesSnapshot(),
                b.getCustomerUserId(),
                customer != null ? customer.getName() : null,
                customer != null ? customer.getEmail() : null,
                customerPhone,
                b.getStartTime(),
                b.getEndTime(),
                b.getStatus(),
                b.getCanceledAt(),
                b.getCanceledByUserId(),
                pendingCompletion,
                b.getCreatedAt()
            );
        }).toList();
    }

    // ─── Customer listing ─────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<CustomerBookingResponse> getCustomerBookings(UUID authId) {
        Instant now = clock.instant();
        UserEntity customer = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("Customer user not found"));

        List<BookingEntity> bookings = bookingRepository.findAllByCustomerUserIdOrderByStartTimeDesc(customer.getId());

        // Batch-load organizations
        Set<UUID> orgIds = bookings.stream().map(BookingEntity::getOrganizationId).collect(Collectors.toSet());
        Map<UUID, OrganizationEntity> orgMap = organizationRepository.findAllById(orgIds)
            .stream().collect(Collectors.toMap(OrganizationEntity::getId, Function.identity()));

        // Batch-load professionals and their users
        Set<UUID> profIds = bookings.stream().map(BookingEntity::getProfessionalId).collect(Collectors.toSet());
        Map<UUID, ProfessionalEntity> profMap = professionalRepository.findAllById(profIds)
            .stream().collect(Collectors.toMap(ProfessionalEntity::getId, Function.identity()));
        Map<UUID, UserEntity> profUserMap = profMap.values().stream()
            .collect(Collectors.toMap(
                ProfessionalEntity::getId,
                p -> userRepository.findById(p.getUserId()).orElseThrow()
            ));

        return bookings.stream().map(b -> {
            OrganizationEntity org = orgMap.get(b.getOrganizationId());
            ProfessionalEntity prof = profMap.get(b.getProfessionalId());
            UserEntity profUser = profUserMap.get(b.getProfessionalId());
            int noticeHours = org != null ? org.getCancellationNoticeHours() : 2;

            // Exact same deadline rule used in cancelByCustomer
            Instant deadline = b.getStartTime().minus(Duration.ofHours(noticeHours));
            boolean canCancel = b.getStatus() == BookingStatus.CONFIRMED && !now.isAfter(deadline);

            return new CustomerBookingResponse(
                b.getId(),
                b.getOrganizationId(),
                org != null ? org.getName() : null,
                org != null ? org.getSlug() : null,
                b.getProfessionalId(),
                profUser != null ? profUser.getName() : null,
                b.getServiceId(),
                b.getServiceNameSnapshot(),
                b.getPriceCentsSnapshot(),
                b.getDurationMinutesSnapshot(),
                b.getStartTime(),
                b.getEndTime(),
                b.getStatus(),
                canCancel,
                b.getCreatedAt()
            );
        }).toList();
    }

    // ─── Helpers ──────────────────────────────────────────────────────────────────

    private void authorizeStaffForBooking(MembershipEntity caller, BookingEntity booking, UUID organizationId) {
        if (caller.getRole() == MemberRole.OWNER) return;
        // COLLABORATOR: must be the professional responsible for this booking
        UserEntity callerUser = userRepository.findById(caller.getUserId())
            .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        ProfessionalEntity ownProf = professionalRepository
            .findByOrganizationIdAndUserId(organizationId, callerUser.getId())
            .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
        if (!ownProf.getId().equals(booking.getProfessionalId())) {
            throw new ResourceNotFoundException("Booking not found");
        }
    }

    private BookingResponse toBookingResponse(BookingEntity booking) {
        return new BookingResponse(
            booking.getId(),
            booking.getOrganizationId(),
            booking.getProfessionalId(),
            booking.getServiceId(),
            booking.getCustomerUserId(),
            booking.getStartTime(),
            booking.getEndTime(),
            booking.getPriceCentsSnapshot(),
            booking.getServiceNameSnapshot(),
            booking.getDurationMinutesSnapshot(),
            booking.getStatus(),
            booking.getCreatedAt()
        );
    }
}
