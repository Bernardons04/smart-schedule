package com.smartschedule.backend.catalog.service;

import com.smartschedule.backend.catalog.dto.ProfessionalResponse;
import com.smartschedule.backend.catalog.dto.SyncProfessionalServicesRequest;
import com.smartschedule.backend.catalog.dto.UpdateProfessionalRequest;
import com.smartschedule.backend.catalog.entity.ProfessionalServiceEntity;
import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.catalog.repository.WorkingHourRepository;
import com.smartschedule.backend.common.exception.BusinessRuleException;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.common.security.MembershipGuard;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfessionalCatalogServiceImpl implements ProfessionalCatalogService {

    private static final Logger log = LoggerFactory.getLogger(ProfessionalCatalogServiceImpl.class);
    private static final int MAX_SYNC_RETRIES = 3;

    private final ProfessionalRepository professionalRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final ServiceRepository serviceRepository;
    private final WorkingHourRepository workingHourRepository;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final MembershipGuard membershipGuard;
    private final ProfessionalSyncTxService syncTxService;
    private final Clock clock;

    public ProfessionalCatalogServiceImpl(ProfessionalRepository professionalRepository,
                                         ProfessionalServiceRepository professionalServiceRepository,
                                         ServiceRepository serviceRepository,
                                         WorkingHourRepository workingHourRepository,
                                         MembershipRepository membershipRepository,
                                         UserRepository userRepository,
                                         MembershipGuard membershipGuard,
                                         ProfessionalSyncTxService syncTxService,
                                         Clock clock) {
        this.professionalRepository = professionalRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.serviceRepository = serviceRepository;
        this.workingHourRepository = workingHourRepository;
        this.membershipRepository = membershipRepository;
        this.userRepository = userRepository;
        this.membershipGuard = membershipGuard;
        this.syncTxService = syncTxService;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProfessionalResponse> listProfessionals(UUID authId, UUID organizationId) {
        membershipGuard.requireActiveMember(organizationId, authId);

        List<ProfessionalEntity> professionals = professionalRepository.findAllByOrganizationId(organizationId);
        List<ProfessionalServiceEntity> allAssociations = professionalServiceRepository.findAllByOrganizationId(organizationId);

        Map<UUID, List<UUID>> servicesByProf = allAssociations.stream()
                .collect(Collectors.groupingBy(
                        ProfessionalServiceEntity::getProfessionalId,
                        Collectors.mapping(ProfessionalServiceEntity::getServiceId, Collectors.toList())
                ));

        List<UUID> userIds = professionals.stream().map(ProfessionalEntity::getUserId).toList();
        Map<UUID, UserEntity> usersMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, u -> u));

        return professionals.stream().map(p -> {
            UserEntity user = usersMap.get(p.getUserId());
            List<UUID> svcIds = servicesByProf.getOrDefault(p.getId(), List.of());
            return toResponse(p, user, svcIds);
        }).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProfessionalResponse getProfessional(UUID authId, UUID organizationId, UUID professionalId) {
        membershipGuard.requireActiveMember(organizationId, authId);

        ProfessionalEntity professional = professionalRepository.findByIdAndOrganizationId(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        UserEntity user = userRepository.findById(professional.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));

        List<UUID> svcIds = professionalServiceRepository
                .findServiceIdsByProfessionalIdAndOrganizationId(professionalId, organizationId);

        return toResponse(professional, user, svcIds);
    }

    @Override
    @Transactional
    public ProfessionalResponse updateProfessional(UUID authId, UUID organizationId, UUID professionalId, UpdateProfessionalRequest request) {
        validateAccessToProfessional(authId, organizationId, professionalId);

        ProfessionalEntity professional = professionalRepository.findByIdAndOrganizationIdForUpdate(professionalId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Professional not found"));

        if (request.bio() != null) {
            professional.setBio(request.bio());
        }

        if (request.isActive() != null) {
            if (Boolean.TRUE.equals(request.isActive())) {
                // Strict readiness triad validation
                validateProfessionalReadiness(organizationId, professional);
                professional.setActive(true);
            } else {
                professional.setActive(false);
            }
        }

        professional.setUpdatedAt(Instant.now(clock));
        ProfessionalEntity saved = professionalRepository.save(professional);

        UserEntity user = userRepository.findById(saved.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));
        List<UUID> svcIds = professionalServiceRepository
                .findServiceIdsByProfessionalIdAndOrganizationId(professionalId, organizationId);

        return toResponse(saved, user, svcIds);
    }

    @Override
    public ProfessionalResponse syncServices(UUID authId, UUID organizationId, UUID professionalId, SyncProfessionalServicesRequest request) {
        validateAccessToProfessional(authId, organizationId, professionalId);

        for (int attempt = 1; attempt <= MAX_SYNC_RETRIES; attempt++) {
            try {
                return syncTxService.executeSyncServicesUnderLocks(organizationId, professionalId, request.serviceIds());
            } catch (OptimisticLockingFailureException ex) {
                log.warn("Concurrent modification detected in service sync for professional {}. Attempt {}/{}",
                        professionalId, attempt, MAX_SYNC_RETRIES);
                if (attempt == MAX_SYNC_RETRIES) {
                    throw new BusinessRuleException("Conflito de concorrência ao sincronizar serviços. Tente novamente.");
                }
            }
        }
        throw new BusinessRuleException("Conflito de concorrência ao sincronizar serviços. Tente novamente.");
    }

    private void validateProfessionalReadiness(UUID organizationId, ProfessionalEntity professional) {
        // 1. Organization member must be active
        MembershipEntity membership = membershipRepository.findById(new MembershipId(organizationId, professional.getUserId()))
                .filter(MembershipEntity::isActive)
                .orElseThrow(() -> new BusinessRuleException("O profissional deve ser um membro ativo da organização"));

        // 2. Must have at least one active associated service
        boolean hasActiveService = professionalServiceRepository.hasActiveServiceAssociated(professional.getId(), organizationId);
        if (!hasActiveService) {
            throw new BusinessRuleException("O profissional deve possuir ao menos um serviço ativo associado");
        }

        // 3. Must have defined working hours (at least 1 interval)
        long workingHoursCount = workingHourRepository.countByProfessionalId(professional.getId());
        if (workingHoursCount == 0) {
            throw new BusinessRuleException("O profissional deve possuir horários de trabalho configurados");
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
            throw new NotOrganizationMemberException("Colaborador não tem permissão para gerenciar outro profissional");
        }
    }

    private ProfessionalResponse toResponse(ProfessionalEntity p, UserEntity user, List<UUID> svcIds) {
        return new ProfessionalResponse(
                p.getId(),
                p.getOrganizationId(),
                p.getUserId(),
                user != null ? user.getName() : null,
                user != null ? user.getEmail() : null,
                user != null ? user.getAvatarUrl() : null,
                p.getBio(),
                p.isActive(),
                svcIds,
                p.getCreatedAt(),
                p.getUpdatedAt()
        );
    }
}
