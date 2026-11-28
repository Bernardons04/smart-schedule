package com.smartschedule.backend.organization.service;

import com.smartschedule.backend.organization.dto.CreateOrganizationRequest;
import com.smartschedule.backend.organization.dto.InviteMemberRequest;
import com.smartschedule.backend.organization.dto.MemberResponse;
import com.smartschedule.backend.organization.dto.OrganizationResponse;
import com.smartschedule.backend.organization.dto.UpdateOrganizationRequest;
import java.util.List;
import java.util.UUID;

public interface OrganizationService {

    OrganizationResponse createOrganization(UUID authId, CreateOrganizationRequest request);

    List<OrganizationResponse> getUserOrganizations(UUID authId);

    OrganizationResponse getOrganization(UUID authId, UUID organizationId);

    OrganizationResponse updateOrganization(UUID authId, UUID organizationId, UpdateOrganizationRequest request);

    List<MemberResponse> getOrganizationMembers(UUID authId, UUID organizationId);

    MemberResponse inviteMember(UUID authId, UUID organizationId, InviteMemberRequest request);

    void deactivateMember(UUID authId, UUID organizationId, UUID targetUserId);

    OrganizationResponse uploadOrganizationLogo(UUID authId, UUID organizationId, byte[] imageBytes, String contentType);

    OrganizationResponse uploadOrganizationCover(UUID authId, UUID organizationId, byte[] imageBytes, String contentType);
}
