package com.smartschedule.backend.identity.config;

import java.util.Collection;
import java.util.Collections;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

public class AuthenticatedUser {

    private final UUID authId;
    private final String email;
    private final String name;
    private final String avatarUrl;
    private final Collection<? extends GrantedAuthority> authorities;

    public AuthenticatedUser(UUID authId, String email, String name, String avatarUrl, Collection<? extends GrantedAuthority> authorities) {
        this.authId = authId;
        this.email = email;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.authorities = authorities != null ? authorities : Collections.emptyList();
    }

    public UUID getAuthId() {
        return authId;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    public static AuthenticatedUser fromJwt(Jwt jwt) {
        UUID authId = UUID.fromString(jwt.getSubject());
        String email = jwt.getClaimAsString("email");

        // Extract name and avatar_url if present
        String name = jwt.getClaimAsString("name");
        String avatarUrl = jwt.getClaimAsString("avatar_url");

        // Fallback to user_metadata map if not top-level
        Object userMetadataObj = jwt.getClaim("user_metadata");
        if (userMetadataObj instanceof java.util.Map<?, ?> meta) {
            if (name == null && meta.get("full_name") != null) {
                name = String.valueOf(meta.get("full_name"));
            } else if (name == null && meta.get("name") != null) {
                name = String.valueOf(meta.get("name"));
            }
            if (avatarUrl == null && meta.get("avatar_url") != null) {
                avatarUrl = String.valueOf(meta.get("avatar_url"));
            }
        }

        return new AuthenticatedUser(authId, email, name, avatarUrl, Collections.emptyList());
    }
}
