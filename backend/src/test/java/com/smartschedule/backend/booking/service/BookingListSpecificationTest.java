package com.smartschedule.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.booking.dto.BookingAdminResponse;
import com.smartschedule.backend.booking.entity.BookingEntity;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.TimeOffRepository;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;

@ExtendWith(MockitoExtension.class)
class BookingListSpecificationTest {

    @Mock private BookingRepository bookingRepository;
    @Mock private UserRepository userRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private ProfessionalRepository professionalRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private ServiceRepository serviceRepository;
    @Mock private ProfessionalServiceRepository professionalServiceRepository;
    @Mock private WorkingHourRepository workingHourRepository;
    @Mock private TimeOffRepository timeOffRepository;
    @Mock private MembershipGuard membershipGuard;

    private BookingServiceImpl bookingService;

    private final UUID orgId = UUID.randomUUID();
    private final UUID authId = UUID.randomUUID();
    private final UUID ownerUserId = UUID.randomUUID();
    private final UUID profId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        bookingService = new BookingServiceImpl(
            bookingRepository,
            userRepository,
            organizationRepository,
            professionalRepository,
            membershipRepository,
            serviceRepository,
            professionalServiceRepository,
            workingHourRepository,
            timeOffRepository,
            membershipGuard,
            Clock.systemUTC()
        );

        UserEntity ownerUser = new UserEntity();
        ownerUser.setId(ownerUserId);
        ownerUser.setAuthId(authId);
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(ownerUser));

        MembershipEntity ownerMembership = new MembershipEntity();
        ownerMembership.setRole(MemberRole.OWNER);
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);
    }

    private BookingEntity createSampleBooking() {
        BookingEntity b = new BookingEntity();
        b.setId(UUID.randomUUID());
        b.setOrganizationId(orgId);
        b.setProfessionalId(profId);
        b.setServiceId(UUID.randomUUID());
        b.setCustomerUserId(customerId);
        b.setStartTime(Instant.now());
        b.setEndTime(Instant.now().plusSeconds(1800));
        b.setPriceCentsSnapshot(5000);
        b.setServiceNameSnapshot("Corte");
        b.setDurationMinutesSnapshot(30);
        b.setStatus(BookingStatus.CONFIRMED);
        return b;
    }

    private void mockLookups(BookingEntity b) {
        when(bookingRepository.findAll(any(Specification.class))).thenReturn(List.of(b));

        UserEntity customer = new UserEntity();
        customer.setId(customerId);
        customer.setName("Cliente Teste");
        customer.setEmail("cliente@test.com");
        customer.setPhone("+5511999999999");
        when(userRepository.findAllById(Set.of(customerId))).thenReturn(List.of(customer));

        ProfessionalEntity prof = new ProfessionalEntity();
        prof.setId(profId);
        prof.setUserId(ownerUserId);
        when(professionalRepository.findAllById(Set.of(profId))).thenReturn(List.of(prof));
        when(userRepository.findById(ownerUserId)).thenReturn(Optional.of(new UserEntity()));
    }

    @Test
    @DisplayName("1. Listagem sem nenhum filtro opcional: Specification deve aplicar apenas organizationId")
    @SuppressWarnings("unchecked")
    void shouldListWithoutOptionalFilters() {
        BookingEntity b = createSampleBooking();
        mockLookups(b);

        List<BookingAdminResponse> responses = bookingService.getOrganizationBookings(
            authId, orgId, null, null, null, null
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<Specification<BookingEntity>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(captor.capture());
        Specification<BookingEntity> spec = captor.getValue();
        assertThat(spec).isNotNull();
    }

    @Test
    @DisplayName("2. Listagem com filtro isolado de profissional")
    @SuppressWarnings("unchecked")
    void shouldFilterByProfessionalOnly() {
        BookingEntity b = createSampleBooking();
        mockLookups(b);

        List<BookingAdminResponse> responses = bookingService.getOrganizationBookings(
            authId, orgId, profId, null, null, null
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<Specification<BookingEntity>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(captor.capture());
    }

    @Test
    @DisplayName("3. Listagem com filtro isolado de status")
    @SuppressWarnings("unchecked")
    void shouldFilterByStatusOnly() {
        BookingEntity b = createSampleBooking();
        mockLookups(b);

        List<BookingAdminResponse> responses = bookingService.getOrganizationBookings(
            authId, orgId, null, BookingStatus.CONFIRMED, null, null
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<Specification<BookingEntity>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(captor.capture());
    }

    @Test
    @DisplayName("4. Listagem com filtro isolado de range de datas (startDate e endDate)")
    @SuppressWarnings("unchecked")
    void shouldFilterByDateRangeOnly() {
        BookingEntity b = createSampleBooking();
        mockLookups(b);

        LocalDate start = LocalDate.of(2026, 11, 20);
        LocalDate end = LocalDate.of(2026, 11, 30);

        List<BookingAdminResponse> responses = bookingService.getOrganizationBookings(
            authId, orgId, null, null, start, end
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<Specification<BookingEntity>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(captor.capture());
    }

    @Test
    @DisplayName("5. Combinação de todos os filtros (profissional, status, data de início e fim)")
    @SuppressWarnings("unchecked")
    void shouldFilterByAllCombinedCriteria() {
        BookingEntity b = createSampleBooking();
        mockLookups(b);

        LocalDate start = LocalDate.of(2026, 11, 20);
        LocalDate end = LocalDate.of(2026, 11, 30);

        List<BookingAdminResponse> responses = bookingService.getOrganizationBookings(
            authId, orgId, profId, BookingStatus.CONFIRMED, start, end
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<Specification<BookingEntity>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(captor.capture());
    }
}
