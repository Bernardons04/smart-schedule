package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.catalog.entity.ServiceEntity;
import com.smartschedule.backend.catalog.repository.ProfessionalServiceRepository;
import com.smartschedule.backend.catalog.repository.ServiceRepository;
import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.dto.PublicOrganizationResponse;
import com.smartschedule.backend.organization.dto.PublicProfessionalDto;
import com.smartschedule.backend.organization.dto.PublicServiceDto;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicOrganizationServiceImpl implements PublicOrganizationService {

    private final OrganizationRepository organizationRepository;
    private final ServiceRepository serviceRepository;
    private final ProfessionalRepository professionalRepository;
    private final MembershipRepository membershipRepository;
    private final ProfessionalServiceRepository professionalServiceRepository;
    private final UserRepository userRepository;

    public PublicOrganizationServiceImpl(
        OrganizationRepository organizationRepository,
        ServiceRepository serviceRepository,
        ProfessionalRepository professionalRepository,
        MembershipRepository membershipRepository,
        ProfessionalServiceRepository professionalServiceRepository,
        UserRepository userRepository
    ) {
        this.organizationRepository = organizationRepository;
        this.serviceRepository = serviceRepository;
        this.professionalRepository = professionalRepository;
        this.membershipRepository = membershipRepository;
        this.professionalServiceRepository = professionalServiceRepository;
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public PublicOrganizationResponse getPublicOrganizationBySlug(String slug) {
        OrganizationEntity org = organizationRepository.findBySlug(slug)
            .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));

        // 1. Fetch strictly active services
        List<ServiceEntity> activeServices = serviceRepository.findAllByOrganizationIdAndIsActiveTrue(org.getId());
        Set<UUID> activeServiceIds = activeServices.stream()
            .map(ServiceEntity::getId)
            .collect(Collectors.toSet());

        List<PublicServiceDto> serviceDtos = activeServices.stream()
            .map(s -> new PublicServiceDto(
                s.getId(),
                s.getName(),
                s.getDescription(),
                s.getImageUrl(),
                s.getPriceCents(),
                s.getCurrency(),
                s.getDurationMinutes()
            ))
            .toList();

        // 2. Fetch professionals and filter strictly:
        //    - professional.isActive == true
        //    - membership.isActive == true
        //    - has at least 1 active service associated
        List<ProfessionalEntity> allProfessionals = professionalRepository.findAllByOrganizationId(org.getId());
        List<PublicProfessionalDto> professionalDtos = new ArrayList<>();

        for (ProfessionalEntity prof : allProfessionals) {
            if (!prof.isActive()) {
                continue;
            }

            Optional<MembershipEntity> activeMembership = membershipRepository
                .findActiveMembership(org.getId(), prof.getUserId());
            if (activeMembership.isEmpty()) {
                continue;
            }

            // Fetch associations and keep strictly active service IDs
            List<UUID> associatedServiceIds = professionalServiceRepository
                .findServiceIdsByProfessionalIdAndOrganizationId(prof.getId(), org.getId());

            List<UUID> matchingActiveServiceIds = associatedServiceIds.stream()
                .filter(activeServiceIds::contains)
                .toList();

            // Must have at least 1 active service
            if (matchingActiveServiceIds.isEmpty()) {
                continue;
            }

            UserEntity user = userRepository.findById(prof.getUserId())
                .orElse(null);
            String name = (user != null) ? user.getName() : "Profissional";
            String avatarUrl = (user != null) ? user.getAvatarUrl() : null;

            professionalDtos.add(new PublicProfessionalDto(
                prof.getId(),
                name,
                avatarUrl,
                prof.getBio(),
                matchingActiveServiceIds
            ));
        }

        return new PublicOrganizationResponse(
            org.getId(),
            org.getName(),
            org.getSlug(),
            org.getLogoUrl(),
            org.getCoverUrl(),
            org.getAddressText(),
            org.getContactPhone(),
            org.getCancellationNoticeHours(),
            org.getPrimaryColor() != null ? org.getPrimaryColor() : "#0F5257",
            org.getThemeMode() != null ? org.getThemeMode() : "dark",
            serviceDtos,
            professionalDtos
        );
    }
}
