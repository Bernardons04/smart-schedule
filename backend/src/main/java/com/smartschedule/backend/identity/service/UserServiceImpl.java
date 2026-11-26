package com.smartschedule.backend.identity.service;

import com.smartschedule.backend.common.exception.ResourceNotFoundException;
import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.exception.IdentityConflictException;
import com.smartschedule.backend.identity.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final UserRegistrationTxService txService;
    private final Clock clock;

    public UserServiceImpl(UserRepository userRepository, UserRegistrationTxService txService, Clock clock) {
        this.userRepository = userRepository;
        this.txService = txService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public UserResponse reconcileUser(UUID authId, String email, String name, String avatarUrl) {
        String normalizedEmail = normalizeEmail(email);
        Instant now = Instant.now(clock);

        // 1. Fast path: lookup by auth_id (returns for returning users)
        Optional<UserEntity> byAuthId = userRepository.findByAuthId(authId);
        if (byAuthId.isPresent()) {
            return UserResponse.fromEntity(byAuthId.get());
        }

        // 2. Lookup by normalized email
        Optional<UserEntity> byEmail = userRepository.findByEmail(normalizedEmail);
        if (byEmail.isPresent()) {
            UserEntity existing = byEmail.get();

            // Conflict check: email already tied to a different auth_id
            if (existing.getAuthId() != null) {
                if (existing.getAuthId().equals(authId)) {
                    return UserResponse.fromEntity(existing);
                }
                throw new IdentityConflictException("Email already linked to another authentication account");
            }

            // Pre-registered user (auth_id is NULL): attempt atomic link in separate tx
            try {
                Optional<UserEntity> linked = txService.tryLinkPreRegisteredUser(authId, normalizedEmail, name, avatarUrl, now);
                if (linked.isPresent()) {
                    return UserResponse.fromEntity(linked.get());
                }
            } catch (DataIntegrityViolationException ex) {
                if (!isUniqueConstraintViolation(ex)) {
                    throw ex;
                }
                // Unique constraint race (SQLState 23505): handled in recovery step below
            }

            // If concurrent thread linked or changed record, re-read deterministically
            return recoverAfterConflict(authId, normalizedEmail);
        }

        // 3. New user insertion attempt in isolated REQUIRES_NEW transaction
        try {
            UUID newId = UUID.randomUUID();
            Optional<UserEntity> inserted = txService.tryInsertUser(newId, authId, normalizedEmail, name, avatarUrl, now);
            if (inserted.isPresent()) {
                return UserResponse.fromEntity(inserted.get());
            }
        } catch (DataIntegrityViolationException ex) {
            if (!isUniqueConstraintViolation(ex)) {
                throw ex;
            }
            // Unique constraint race (SQLState 23505): handled in recovery step below
        }

        // Recovery: read clean state in separate tx to resolve race conditions
        return recoverAfterConflict(authId, normalizedEmail);
    }

    /**
     * Returns true only when the root cause is a PostgreSQL unique constraint violation (SQLState 23505).
     * All other DataIntegrityViolationException causes must be propagated without recovery.
     */
    private boolean isUniqueConstraintViolation(DataIntegrityViolationException ex) {
        Throwable cause = ex.getCause();
        while (cause != null) {
            if (cause instanceof PSQLException psql && "23505".equals(psql.getSQLState())) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private UserResponse recoverAfterConflict(UUID authId, String normalizedEmail) {
        Optional<UserEntity> byAuth = txService.findByAuthIdInNewTx(authId);
        if (byAuth.isPresent()) {
            return UserResponse.fromEntity(byAuth.get());
        }

        Optional<UserEntity> byMail = txService.findByEmailInNewTx(normalizedEmail);
        if (byMail.isPresent()) {
            UserEntity user = byMail.get();
            if (authId.equals(user.getAuthId())) {
                return UserResponse.fromEntity(user);
            }
            throw new IdentityConflictException("Email already linked to another authentication account");
        }

        throw new IllegalStateException("User registration could not be resolved after concurrent collision");
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UUID authId) {
        return userRepository.findByAuthId(authId)
            .map(UserResponse::fromEntity)
            .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));
    }

    @Override
    @Transactional
    public UserResponse updateProfile(UUID authId, UpdateProfileRequest request) {
        UserEntity user = userRepository.findByAuthId(authId)
            .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));

        if (request.name() != null && !request.name().isBlank()) {
            user.setName(request.name().trim());
        }
        if (request.phone() != null) {
            user.setPhone(request.phone().trim());
        }
        user.setUpdatedAt(Instant.now(clock));

        UserEntity saved = userRepository.save(user);
        return UserResponse.fromEntity(saved);
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email must not be empty");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
