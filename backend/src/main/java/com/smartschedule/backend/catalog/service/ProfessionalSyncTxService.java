package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceEntity;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfessionalSyncTxService {

    private static final Logger log = LoggerFactory.getLogger(ProfessionalSyncTxService.class);

    private final ProfessionalRepository professionalRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final ServiceRepository serviceRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public ProfessionalSyncTxService(ProfessionalRepository professionalRepository,
                                     ProfessionalServiceRepository professionalServiceRepository,
                                     ServiceRepository serviceRepository,
                                     UserRepository userRepository,
                                     Clock clock) {
        this.professionalRepository = professionalRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.serviceRepository = serviceRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ProfessionalResponse executeSyncServicesUnderLocks(UUID organizationId, UUID professionalId, List<UUID> requestedServiceIds) {
        // Step 1: Initial query of currently associated service IDs
        List<UUID> currentServiceIds = professionalServiceRepository
                .findServiceIdsByProfessionalIdAndOrganizationId(professionalId, organizationId);

        // Step 2: Union of currently associated and requested service IDs, sorted by UUID ASC (Global lock order: Services -> Professionals)
        Set<UUID> allServiceIdsToLock = new HashSet<>(currentServiceIds);
        allServiceIdsToLock.addAll(requestedServiceIds);

        List<UUID> sortedServiceIds = allServiceIdsToLock.stream().sorted().toList();
        List<ServiceEntity> lockedServices = new ArrayList<>();

        for (UUID svcId : sortedServiceIds) {
            ServiceEntity service = serviceRepository.findByIdAndOrganizationIdForUpdate(svcId, organizationId)
                    .orElseThrow(() -> new ResourceNotFoundException("Service not found in this organization: " + svcId));
            lockedServices.add(service);
        }

        // Validate that all requested services are active
        Set<UUID> requestedSet = new HashSet<>(requestedServiceIds);
        for (ServiceEntity service : lockedServices) {
            if (requestedSet.contains(service.getId()) && !Boolean.TRUE.equals(service.getIsActive())) {
                throw new BusinessRuleException("Cannot associate an inactive service: " + service.getName());
            }
        }

        // Step 3: Lock professional under tenant scope
        ProfessionalEntity professional = professionalRepository.findByIdAndOrganizationIdForUpdate(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        // Step 4: Strict post-lock verification
        List<UUID> postLockCurrentServiceIds = professionalServiceRepository
                .findServiceIdsByProfessionalIdAndOrganizationId(professionalId, organizationId);

        if (!allServiceIdsToLock.containsAll(postLockCurrentServiceIds)) {
            // A concurrent association was added that wasn't locked in Step 2. Abort with rollback to prevent race conditions.
            throw new OptimisticLockingFailureException("Associated services changed concurrently during lock acquisition");
        }

        // Step 5: Mutate associations
        professionalServiceRepository.deleteAllByProfessionalIdAndOrganizationId(professionalId, organizationId);

        Instant now = Instant.now(clock);
        for (UUID svcId : requestedServiceIds) {
            professionalServiceRepository.save(new ProfessionalServiceEntity(professionalId, svcId, organizationId, now));
        }

        // Step 6: Recalculate readiness
        // If professional is active but now has no active services, automatically deactivate
        boolean hasActiveServices = lockedServices.stream()
                .anyMatch(s -> requestedSet.contains(s.getId()) && Boolean.TRUE.equals(s.getIsActive()));

        if (professional.isActive() && !hasActiveServices) {
            log.info("Professional {} automatically deactivated due to loss of all active services", professionalId);
            professional.setActive(false);
            professional.setUpdatedAt(now);
            professionalRepository.save(professional);
        }

        UserEntity user = userRepository.findById(professional.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));

        return new ProfessionalResponse(
                professional.getId(),
                professional.getOrganizationId(),
                professional.getUserId(),
                user.getName(),
                user.getEmail(),
                user.getAvatarUrl(),
                professional.getBio(),
                professional.isActive(),
                requestedServiceIds,
                professional.getCreatedAt(),
                professional.getUpdatedAt()
        );
    }
}
