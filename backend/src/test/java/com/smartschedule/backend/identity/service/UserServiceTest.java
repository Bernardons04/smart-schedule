package com.smartschedule.backend.identity.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartschedule.backend.common.config.TimeConfig;
import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import com.smartschedule.backend.identity.entity.UserEntity;
import com.smartschedule.backend.identity.exception.IdentityConflictException;
import com.smartschedule.backend.identity.repository.UserRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserRegistrationTxService txService;

    private UserService userService;
    private final Clock clock = new TimeConfig().clock();

    @BeforeEach
    void setUp() {
        userService = new UserServiceImpl(userRepository, txService, clock);
    }

    @Test
    void shouldReturnExistingUserWhenFoundByAuthId() {
        UUID authId = UUID.randomUUID();
        UserEntity existing = new UserEntity(
            UUID.randomUUID(),
            authId,
            "test@example.com",
            "Existing User",
            "https://avatar.com",
            "+5511999999999",
            Instant.now(clock),
            Instant.now(clock)
        );

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(existing));

        UserResponse response = userService.reconcileUser(authId, "test@example.com", "Name", "avatar");

        assertNotNull(response);
        assertEquals(authId, response.authId());
        assertEquals("Existing User", response.name());
        verify(userRepository, never()).findByEmail(any());
        verify(txService, never()).tryInsertUser(any(), any(), any(), any(), any(), any());
    }

    @Test
    void shouldLinkPreRegisteredUserWhenAuthIdIsNull() {
        UUID authId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String email = "collab@example.com";
        UserEntity preRegistered = new UserEntity(userId, null, email, null, null, null, Instant.now(clock), Instant.now(clock));
        UserEntity linked = new UserEntity(userId, authId, email, "Collab Name", "avatar", null, Instant.now(clock), Instant.now(clock));

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(preRegistered));
        when(txService.tryLinkPreRegisteredUser(eq(authId), eq(email), eq("Collab Name"), eq("avatar"), any()))
            .thenReturn(Optional.of(linked));

        UserResponse response = userService.reconcileUser(authId, email, "Collab Name", "avatar");

        assertNotNull(response);
        assertEquals(authId, response.authId());
        assertEquals("Collab Name", response.name());
    }

    @Test
    void shouldThrowIdentityConflictWhenEmailAlreadyLinkedToAnotherAuthId() {
        UUID authId = UUID.randomUUID();
        UUID otherAuthId = UUID.randomUUID();
        String email = "taken@example.com";
        UserEntity otherUser = new UserEntity(UUID.randomUUID(), otherAuthId, email, "Other", null, null, Instant.now(clock), Instant.now(clock));

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(otherUser));

        assertThrows(IdentityConflictException.class, () ->
            userService.reconcileUser(authId, email, "Intruder", null)
        );
    }

    @Test
    void shouldInsertNewUserWhenNotFound() {
        UUID authId = UUID.randomUUID();
        String email = "newuser@example.com";
        UserEntity created = new UserEntity(UUID.randomUUID(), authId, email, "New User", null, null, Instant.now(clock), Instant.now(clock));

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(txService.tryInsertUser(any(), eq(authId), eq(email), eq("New User"), any(), any()))
            .thenReturn(Optional.of(created));

        UserResponse response = userService.reconcileUser(authId, email, "New User", null);

        assertNotNull(response);
        assertEquals(authId, response.authId());
        assertEquals(email, response.email());
    }

    @Test
    void shouldUpdateUserProfilePhoneAndName() {
        UUID authId = UUID.randomUUID();
        UserEntity user = new UserEntity(UUID.randomUUID(), authId, "user@example.com", "Old Name", null, null, Instant.now(clock), Instant.now(clock));

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.of(user));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateProfileRequest request = new UpdateProfileRequest("New Name", "+5511988887777");
        UserResponse response = userService.updateProfile(authId, request);

        assertEquals("New Name", response.name());
        assertEquals("+5511988887777", response.phone());
    }

    @Test
    void shouldPropagateNonUniqueViolationDuringInsert() {
        UUID authId = UUID.randomUUID();
        String email = "newuser@example.com";

        // Simulate a non-uniqueness integrity error (e.g. check constraint — SQLState 23514)
        PSQLException psqlEx = new PSQLException("check constraint violated", PSQLState.CHECK_VIOLATION);
        DataIntegrityViolationException div = new DataIntegrityViolationException("check violation", psqlEx);

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());
        when(txService.tryInsertUser(any(), eq(authId), eq(email), any(), any(), any()))
            .thenThrow(div);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
            () -> userService.reconcileUser(authId, email, "New User", null));

        // recoverAfterConflict must NOT be called (no findByAuthId/findByEmail on txService)
        verify(txService, never()).findByAuthIdInNewTx(any());
        verify(txService, never()).findByEmailInNewTx(any());
        assertEquals(div, thrown);
    }

    @Test
    void shouldPropagateNonUniqueViolationDuringPreRegisteredLink() {
        UUID authId = UUID.randomUUID();
        String email = "collab@example.com";
        UserEntity preRegistered = new UserEntity(
            UUID.randomUUID(), null, email, null, null, null, Instant.now(clock), Instant.now(clock));

        // Simulate a non-uniqueness integrity error during link (e.g. foreign key — SQLState 23503)
        PSQLException psqlEx = new PSQLException("foreign key violation", PSQLState.FOREIGN_KEY_VIOLATION);
        DataIntegrityViolationException div = new DataIntegrityViolationException("fk violation", psqlEx);

        when(userRepository.findByAuthId(authId)).thenReturn(Optional.empty());
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(preRegistered));
        when(txService.tryLinkPreRegisteredUser(eq(authId), eq(email), any(), any(), any()))
            .thenThrow(div);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
            () -> userService.reconcileUser(authId, email, "Collab", null));

        verify(txService, never()).findByAuthIdInNewTx(any());
        verify(txService, never()).findByEmailInNewTx(any());
        assertEquals(div, thrown);
    }
}
