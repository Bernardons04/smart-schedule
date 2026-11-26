package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.UpdateWorkingHoursRequest;
import com.smartschedule.backend.catalog.dto.WorkingHourIntervalDto;
import com.smartschedule.backend.catalog.dto.WorkingHourResponse;
import com.smartschedule.backend.catalog.entity.WorkingHourEntity;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkingHoursServiceImpl implements WorkingHoursService {

    private static final Logger log = LoggerFactory.getLogger(WorkingHoursServiceImpl.class);

    private final WorkingHourRepository workingHourRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipGuard membershipGuard;
    private final Clock clock;

    public WorkingHoursServiceImpl(WorkingHourRepository workingHourRepository,
                                  ProfessionalRepository professionalRepository,
                                  MembershipGuard membershipGuard,
                                  Clock clock) {
        this.workingHourRepository = workingHourRepository;
        this.professionalRepository = professionalRepository;
        this.membershipGuard = membershipGuard;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public WorkingHourResponse getWorkingHours(UUID authId, UUID organizationId, UUID professionalId) {
        membershipGuard.requireActiveMember(organizationId, authId);

        // Verify professional belongs to the organization
        professionalRepository.findByIdAndOrganizationId(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        List<WorkingHourEntity> entities = workingHourRepository
                .findAllByProfessionalIdOrderByDayOfWeekAscStartTimeAsc(professionalId);

        List<WorkingHourIntervalDto> intervals = entities.stream()
                .map(e -> new WorkingHourIntervalDto(e.getDayOfWeek(), e.getStartTime(), e.getEndTime()))
                .toList();

        return new WorkingHourResponse(professionalId, intervals);
    }

    @Override
    @Transactional
    public WorkingHourResponse updateWorkingHours(UUID authId, UUID organizationId, UUID professionalId, UpdateWorkingHoursRequest request) {
        validateAccessToProfessional(authId, organizationId, professionalId);

        List<WorkingHourIntervalDto> intervals = request.intervals();

        // 1. Validate intervals semantic integrity: start < end, 1 <= day <= 7, no overlap [start, end)
        validateIntervals(intervals);

        // 2. Acquire tenant-scoped pessimistic lock on the professional (no lock on services or org to prevent cycles)
        ProfessionalEntity professional = professionalRepository.findByIdAndOrganizationIdForUpdate(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        // 3. Atomically replace schedule
        workingHourRepository.deleteAllByProfessionalId(professionalId);

        Instant now = Instant.now(clock);
        List<WorkingHourEntity> entitiesToSave = new ArrayList<>();
        for (WorkingHourIntervalDto interval : intervals) {
            entitiesToSave.add(new WorkingHourEntity(
                    UUID.randomUUID(),
                    professionalId,
                    interval.dayOfWeek(),
                    interval.startTime(),
                    interval.endTime(),
                    now
            ));
        }
        workingHourRepository.saveAll(entitiesToSave);

        // 4. Automatic deactivation if schedule becomes empty
        if (intervals.isEmpty() && professional.isActive()) {
            log.info("Professional {} automatically deactivated due to empty working hours schedule", professionalId);
            professional.setActive(false);
            professional.setUpdatedAt(now);
            professionalRepository.save(professional);
        }

        // Return ordered intervals
        List<WorkingHourIntervalDto> sortedIntervals = intervals.stream()
                .sorted(Comparator.comparing(WorkingHourIntervalDto::dayOfWeek)
                        .thenComparing(WorkingHourIntervalDto::startTime))
                .toList();

        return new WorkingHourResponse(professionalId, sortedIntervals);
    }

    private void validateIntervals(List<WorkingHourIntervalDto> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return; // Empty schedule is allowed
        }

        // Group intervals by dayOfWeek
        Map<Integer, List<WorkingHourIntervalDto>> byDay = intervals.stream()
                .collect(Collectors.groupingBy(WorkingHourIntervalDto::dayOfWeek));

        for (Map.Entry<Integer, List<WorkingHourIntervalDto>> entry : byDay.entrySet()) {
            int day = entry.getKey();
            if (day < 1 || day > 7) {
                throw new BusinessRuleException("dayOfWeek must be between 1 and 7, got: " + day);
            }

            List<WorkingHourIntervalDto> dayIntervals = entry.getValue();

            // Validate start < end for each interval
            for (WorkingHourIntervalDto interval : dayIntervals) {
                if (!interval.startTime().isBefore(interval.endTime())) {
                    throw new BusinessRuleException(String.format(
                            "Invalid interval on day %d: startTime (%s) must be before endTime (%s)",
                            day, interval.startTime(), interval.endTime()
                    ));
                }
            }

            // Sort by startTime
            dayIntervals.sort(Comparator.comparing(WorkingHourIntervalDto::startTime));

            // Check overlap under half-open [start, end) semantics:
            // max(A.start, B.start) < min(A.end, B.end)
            // Since sorted by start, A.start <= B.start. Overlap occurs iff B.start < A.end.
            // Adjacent intervals (A.end == B.start) are VALID!
            for (int i = 0; i < dayIntervals.size() - 1; i++) {
                WorkingHourIntervalDto current = dayIntervals.get(i);
                WorkingHourIntervalDto next = dayIntervals.get(i + 1);

                if (next.startTime().isBefore(current.endTime())) {
                    throw new BusinessRuleException(String.format(
                            "Overlapping intervals on day %d: [%s, %s) and [%s, %s)",
                            day, current.startTime(), current.endTime(), next.startTime(), next.endTime()
                    ));
                }
            }
        }
    }

    private void validateAccessToProfessional(UUID authId, UUID organizationId, UUID professionalId) {
        MembershipEntity requesterMembership = membershipGuard.requireActiveMember(organizationId, authId);

        if (requesterMembership.getRole() == MemberRole.OWNER) {
            return; // OWNER can manage any professional
        }

        // COLLABORATOR can only manage their own profile
        ProfessionalEntity prof = professionalRepository.findByIdAndOrganizationId(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (!prof.getUserId().equals(requesterMembership.getUserId())) {
            throw new NotOrganizationMemberException("Colaborador não tem permissão para gerenciar a grade de outro profissional");
        }
    }
}
