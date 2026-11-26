package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import com.smartschedule.backend.organization.entity.OrganizationEntity;
import com.smartschedule.backend.organization.entity.ProfessionalEntity;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import com.smartschedule.backend.organization.repository.OrganizationRepository;
import com.smartschedule.backend.organization.repository.ProfessionalRepository;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrganizationTxService {

    private final OrganizationRepository organizationRepository;
    private final MembershipRepository membershipRepository;
    private final ProfessionalRepository professionalRepository;

    public OrganizationTxService(OrganizationRepository organizationRepository,
                                 MembershipRepository membershipRepository,
                                 ProfessionalRepository professionalRepository) {
        this.organizationRepository = organizationRepository;
        this.membershipRepository = membershipRepository;
        this.professionalRepository = professionalRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public OrganizationEntity tryCreateOrganization(UUID orgId, String name, String slug,
                                                    String logoUrl, String coverUrl,
                                                    String addressText, String contactPhone,
                                                    int cancellationNoticeHours,
                                                    UUID ownerUserId, Instant now) {
        // 1. Insert organization
        OrganizationEntity org = new OrganizationEntity(
            orgId, name, slug, logoUrl, coverUrl, addressText, contactPhone,
            cancellationNoticeHours, now, now
        );
        OrganizationEntity savedOrg = organizationRepository.saveAndFlush(org);

        // 2. Insert owner membership
        MembershipEntity membership = new MembershipEntity(
            new MembershipId(savedOrg.getId(), ownerUserId),
            MemberRole.OWNER,
            true,
            now
        );
        membershipRepository.saveAndFlush(membership);

        // 3. Insert inactive professional profile
        ProfessionalEntity professional = new ProfessionalEntity(
            UUID.randomUUID(),
            savedOrg.getId(),
            ownerUserId,
            null,
            false,
            now,
            now
        );
        professionalRepository.saveAndFlush(professional);

        return savedOrg;
    }
}
