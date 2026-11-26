package com.smartschedule.backend.identity.service;

import com.smartschedule.backend.identity.dto.UpdateProfileRequest;
import com.smartschedule.backend.identity.dto.UserResponse;
import java.util.UUID;

public interface UserService {

    UserResponse reconcileUser(UUID authId, String email, String name, String avatarUrl);

    UserResponse getCurrentUser(UUID authId);

    UserResponse updateProfile(UUID authId, UpdateProfileRequest request);
}
