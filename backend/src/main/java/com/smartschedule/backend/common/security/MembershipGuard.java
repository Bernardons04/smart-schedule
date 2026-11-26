package com.smartschedule.backend.common.security;

import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.exception.NotOrganizationMemberException;
import com.smartschedule.backend.organization.repository.MembershipRepository;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class MembershipGuard {

    private final UserRepository userRepository;
    private final MembershipRepository membershipRepository;

    public MembershipGuard(UserRepository userRepository, MembershipRepository membershipRepository) {
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
    }

    public MembershipEntity requireActiveMember(UUID organizationId, UUID authId) {
        UserEntity user = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new NotOrganizationMemberException("User not found or not registered"));

        return membershipRepository.findActiveMembership(organizationId, user.getId())
            .orElseThrow(() -> new NotOrganizationMemberException("User is not an active member of this organization"));
    }

    public MembershipEntity requireOwner(UUID organizationId, UUID authId) {
        MembershipEntity membership = requireActiveMember(organizationId, authId);
        if (membership.getRole() != MemberRole.OWNER) {
            throw new NotOrganizationMemberException("User does not have OWNER role in this organization");
        }
        return membership;
    }
}
