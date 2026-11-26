package com.smartschedule.backend.identity.service;

import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRegistrationTxService {

    private final UserRepository userRepository;

    public UserRegistrationTxService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UserEntity> tryLinkPreRegisteredUser(UUID authId, String email, String name, String avatarUrl, Instant now) {
        int updated = userRepository.linkPreRegisteredUser(authId, email, name, avatarUrl, now);
        if (updated > 0) {
            return userRepository.findByAuthId(authId);
        }
        return Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<UserEntity> tryInsertUser(UUID id, UUID authId, String email, String name, String avatarUrl, Instant now) {
        int inserted = userRepository.insertUserOnConflictDoNothing(id, authId, email, name, avatarUrl, now);
        if (inserted > 0) {
            return userRepository.findByAuthId(authId);
        }
        return Optional.empty();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<UserEntity> findByAuthIdInNewTx(UUID authId) {
        return userRepository.findByAuthId(authId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public Optional<UserEntity> findByEmailInNewTx(String email) {
        return userRepository.findByEmail(email);
    }
}
