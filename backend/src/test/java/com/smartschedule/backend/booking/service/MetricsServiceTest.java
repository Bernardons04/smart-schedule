package com.smartschedule.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.booking.dto.OrganizationMetricsResponse;
import com.smartschedule.backend.booking.entity.BookingStatus;
import com.smartschedule.backend.booking.repository.BookingRepository;
import com.smartschedule.backend.booking.repository.DailyCompletedAggregateProjection;
import com.smartschedule.backend.booking.repository.StatusAggregateProjection;
import com.smartschedule.backend.booking.repository.TopServiceAggregateProjection;
import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MetricsServiceTest {

    private BookingRepository bookingRepository;
    private UserRepository userRepository;
    private ProfessionalRepository professionalRepository;
    private MembershipGuard membershipGuard;
    private Clock clock;
    private MetricsServiceImpl metricsService;

    private final UUID authId = UUID.randomUUID();
    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID profId = UUID.randomUUID();

    // Fixed instant: 2026-11-26 15:00:00 UTC (12:00:00 BRT)
    private final Instant fixedNow = Instant.parse("2026-11-26T15:00:00Z");

    @BeforeEach
    void setUp() {
        bookingRepository = mock(BookingRepository.class);
        userRepository = mock(UserRepository.class);
        professionalRepository = mock(ProfessionalRepository.class);
        membershipGuard = mock(MembershipGuard.class);
        clock = Clock.fixed(fixedNow, TimeConfig.DEFAULT_ZONE);

        metricsService = new MetricsServiceImpl(
            bookingRepository,
            userRepository,
            professionalRepository,
            membershipGuard,
            clock
        );

        UserEntity user = new UserEntity();
        user.setId(userId);
        user.setAuthId(authId);
        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("should calculate metrics, rates and continuous timeline for OWNER on 30d period")
    void shouldCalculateMetricsForOwner() {
        MembershipEntity ownerMembership = new MembershipEntity();
        ownerMembership.setRole(MemberRole.OWNER);
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        when(bookingRepository.countPendingCompletionBookings(eq(orgId), eq(null), eq(fixedNow)))
            .thenReturn(4L);

        StatusAggregateProjection completedProj = mock(StatusAggregateProjection.class);
        when(completedProj.getStatus()).thenReturn(BookingStatus.COMPLETED);
        when(completedProj.getCount()).thenReturn(10L);
        when(completedProj.getSumPriceCents()).thenReturn(50000L); // R$ 500,00

        StatusAggregateProjection noShowProj = mock(StatusAggregateProjection.class);
        when(noShowProj.getStatus()).thenReturn(BookingStatus.NO_SHOW);
        when(noShowProj.getCount()).thenReturn(2L);
        when(noShowProj.getSumPriceCents()).thenReturn(0L);

        StatusAggregateProjection canceledProj = mock(StatusAggregateProjection.class);
        when(canceledProj.getStatus()).thenReturn(BookingStatus.CANCELED);
        when(canceledProj.getCount()).thenReturn(1L);
        when(canceledProj.getSumPriceCents()).thenReturn(0L);

        StatusAggregateProjection confirmedProj = mock(StatusAggregateProjection.class);
        when(confirmedProj.getStatus()).thenReturn(BookingStatus.CONFIRMED);
        when(confirmedProj.getCount()).thenReturn(5L);
        when(confirmedProj.getSumPriceCents()).thenReturn(0L);

        when(bookingRepository.aggregateStatusMetrics(eq(orgId), eq(null), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of(completedProj, noShowProj, canceledProj, confirmedProj));

        TopServiceAggregateProjection top1 = mock(TopServiceAggregateProjection.class);
        UUID s1 = UUID.randomUUID();
        when(top1.getServiceId()).thenReturn(s1);
        when(top1.getServiceName()).thenReturn("Corte");
        when(top1.getCompletedCount()).thenReturn(8L);
        when(top1.getRevenueCents()).thenReturn(40000L);

        when(bookingRepository.aggregateTopServices(eq(orgId), eq(null), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of(top1));

        DailyCompletedAggregateProjection b1 = mock(DailyCompletedAggregateProjection.class);
        when(b1.getStartTime()).thenReturn(Instant.parse("2026-11-26T13:00:00Z")); // today in BRT
        when(b1.getPriceCents()).thenReturn(5000);

        when(bookingRepository.findCompletedBookingsForTimeline(eq(orgId), eq(null), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of(b1));

        OrganizationMetricsResponse res = metricsService.getOrganizationMetrics(authId, orgId, "30d", null);

        // 1. Operational live gauge
        assertThat(res.operational().pendingCompletionCount()).isEqualTo(4L);

        // 2. Period metrics
        assertThat(res.period().key()).isEqualTo("30d");
        assertThat(res.period().totalRevenueCents()).isEqualTo(50000L);
        assertThat(res.period().completedCount()).isEqualTo(10L);
        assertThat(res.period().totalBookings()).isEqualTo(18L); // 10 + 2 + 1 + 5

        // noShowRate = 2 / (10 + 2) * 100 = 16.7%
        assertThat(res.period().noShowRate()).isEqualTo(16.7);

        // cancellationRate = 1 / (10 + 2 + 1) * 100 = 7.7% (denominador de status resolvidos)
        assertThat(res.period().cancellationRate()).isEqualTo(7.7);

        // averageTicket = 50000 / 10 = 5000
        assertThat(res.period().averageTicketCents()).isEqualTo(5000L);

        // 3. Daily timeline continuous: exactly 30 days for 30d
        assertThat(res.period().dailyTimeline()).hasSize(30);

        // Today has 1 completed booking
        LocalDate todayInSp = LocalDate.of(2026, 11, 26);
        var todayTimeline = res.period().dailyTimeline().stream()
            .filter(d -> d.date().equals(todayInSp))
            .findFirst()
            .orElseThrow();
        assertThat(todayTimeline.completedCount()).isEqualTo(1L);
        assertThat(todayTimeline.revenueCents()).isEqualTo(5000L);

        // 4. Top Services
        assertThat(res.period().topServices()).hasSize(1);
        assertThat(res.period().topServices().get(0).serviceName()).isEqualTo("Corte");
    }

    @Test
    @DisplayName("should force effectiveProfessionalId for COLLABORATOR ignoring requested filter")
    void shouldForceProfessionalIdForCollaborator() {
        MembershipEntity collabMembership = new MembershipEntity();
        collabMembership.setRole(MemberRole.COLLABORATOR);
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(collabMembership);

        ProfessionalEntity ownProf = new ProfessionalEntity();
        ownProf.setId(profId);
        when(professionalRepository.findByOrganizationIdAndUserId(orgId, userId)).thenReturn(Optional.of(ownProf));

        UUID otherProfId = UUID.randomUUID();

        when(bookingRepository.countPendingCompletionBookings(eq(orgId), eq(profId), eq(fixedNow)))
            .thenReturn(1L);
        when(bookingRepository.aggregateStatusMetrics(eq(orgId), eq(profId), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of());
        when(bookingRepository.aggregateTopServices(eq(orgId), eq(profId), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of());
        when(bookingRepository.findCompletedBookingsForTimeline(eq(orgId), eq(profId), any(Instant.class), any(Instant.class)))
            .thenReturn(List.of());

        // Call passing otherProfId
        OrganizationMetricsResponse res = metricsService.getOrganizationMetrics(authId, orgId, "7d", otherProfId);

        assertThat(res.operational().pendingCompletionCount()).isEqualTo(1L);
        assertThat(res.period().key()).isEqualTo("7d");
        assertThat(res.period().dailyTimeline()).hasSize(7);
        assertThat(res.period().totalRevenueCents()).isEqualTo(0L);
        assertThat(res.period().noShowRate()).isEqualTo(0.0);
        assertThat(res.period().cancellationRate()).isEqualTo(0.0);
    }

    @Test
    @DisplayName("should throw BusinessRuleException for invalid period")
    void shouldRejectInvalidPeriod() {
        MembershipEntity ownerMembership = new MembershipEntity();
        ownerMembership.setRole(MemberRole.OWNER);
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        assertThatThrownBy(() -> metricsService.getOrganizationMetrics(authId, orgId, "invalid", null))
            .isInstanceOf(BusinessRuleException.class)
            .hasMessageContaining("Período inválido");
    }

    @Test
    @DisplayName("should return 0.0 rates without division by zero when there are no bookings")
    void shouldHandleEmptyStateGracefully() {
        MembershipEntity ownerMembership = new MembershipEntity();
        ownerMembership.setRole(MemberRole.OWNER);
        when(membershipGuard.requireActiveMember(orgId, authId)).thenReturn(ownerMembership);

        when(bookingRepository.countPendingCompletionBookings(eq(orgId), eq(null), eq(fixedNow))).thenReturn(0L);
        when(bookingRepository.aggregateStatusMetrics(eq(orgId), eq(null), any(), any())).thenReturn(List.of());
        when(bookingRepository.aggregateTopServices(eq(orgId), eq(null), any(), any())).thenReturn(List.of());
        when(bookingRepository.findCompletedBookingsForTimeline(eq(orgId), eq(null), any(), any())).thenReturn(List.of());

        OrganizationMetricsResponse res = metricsService.getOrganizationMetrics(authId, orgId, "month", null);

        assertThat(res.operational().pendingCompletionCount()).isEqualTo(0L);
        assertThat(res.period().totalBookings()).isEqualTo(0L);
        assertThat(res.period().totalRevenueCents()).isEqualTo(0L);
        assertThat(res.period().noShowRate()).isEqualTo(0.0);
        assertThat(res.period().cancellationRate()).isEqualTo(0.0);
        assertThat(res.period().averageTicketCents()).isEqualTo(0L);
        assertThat(res.period().topServices()).isEmpty();
    }
}
