package com.smartschedule.backend.identity.repository;

import com.smartschedule.backend.identity.entity.UserEntity;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByAuthId(UUID authId);

    Optional<UserEntity> findByEmail(String email);

    @Modifying
    @Query(value = """
        UPDATE users
        SET auth_id = :authId,
            name = COALESCE(:name, name),
            avatar_url = COALESCE(:avatarUrl, avatar_url),
            updated_at = :now
        WHERE email = :email AND auth_id IS NULL
    """, nativeQuery = true)
    int linkPreRegisteredUser(
        @Param("authId") UUID authId,
        @Param("email") String email,
        @Param("name") String name,
        @Param("avatarUrl") String avatarUrl,
        @Param("now") Instant now
    );

    @Modifying
    @Query(value = """
        INSERT INTO users (id, auth_id, email, name, avatar_url, created_at, updated_at)
        VALUES (:id, :authId, :email, :name, :avatarUrl, :now, :now)
        ON CONFLICT (email) DO NOTHING
    """, nativeQuery = true)
    int insertUserOnConflictDoNothing(
        @Param("id") UUID id,
        @Param("authId") UUID authId,
        @Param("email") String email,
        @Param("name") String name,
        @Param("avatarUrl") String avatarUrl,
        @Param("now") Instant now
    );
    @Modifying(clearAutomatically = true)
    @Query("UPDATE UserEntity u SET u.phone = :phone, u.updatedAt = :now WHERE u.id = :userId AND (u.phone IS NULL OR trim(u.phone) = '')")
    int updatePhoneIfNull(
        @Param("userId") UUID userId,
        @Param("phone") String phone,
        @Param("now") Instant now
    );
}
