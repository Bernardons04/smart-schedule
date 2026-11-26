package com.smartschedule.backend.organization.repository;

import com.smartschedule.backend.organization.entity.MemberRole;
import com.smartschedule.backend.organization.entity.MembershipEntity;
import com.smartschedule.backend.organization.entity.MembershipId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface MembershipRepository extends JpaRepository<MembershipEntity, MembershipId> {

    @Query("SELECT m FROM MembershipEntity m WHERE m.id.organizationId = :orgId AND m.id.userId = :userId AND m.isActive = true")
    Optional<MembershipEntity> findActiveMembership(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    @Query("SELECT m FROM MembershipEntity m WHERE m.id.userId = :userId AND m.isActive = true")
    List<MembershipEntity> findActiveMembershipsByUserId(@Param("userId") UUID userId);

    @Query("SELECT m FROM MembershipEntity m WHERE m.id.organizationId = :orgId AND m.isActive = true")
    List<MembershipEntity> findActiveMembershipsByOrganizationId(@Param("orgId") UUID orgId);

    @Query("SELECT m FROM MembershipEntity m WHERE m.id.organizationId = :orgId")
    List<MembershipEntity> findAllByOrganizationId(@Param("orgId") UUID orgId);

    @Query("SELECT COUNT(m) FROM MembershipEntity m WHERE m.id.organizationId = :orgId AND m.role = :role AND m.isActive = true")
    long countByOrganizationIdAndRoleAndIsActiveTrue(@Param("orgId") UUID orgId, @Param("role") MemberRole role);
}
