package com.smartschedule.backend.common.security;

import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;

public final class AuthUtils {

    private AuthUtils() {}

    public static UUID getAuthId(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw new IllegalArgumentException("Authentication required with valid JWT principal");
        }
        return UUID.fromString(jwt.getSubject());
    }
}
