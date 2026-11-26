package com.smartschedule.backend.identity.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

class SupabaseJwtValidatorTest {

    private SupabaseJwtValidator validator;
    private final String expectedIssuer = "https://test.supabase.co/auth/v1";
    private final String expectedAudience = "authenticated";

    @BeforeEach
    void setUp() {
        validator = new SupabaseJwtValidator(expectedIssuer, expectedAudience);
    }

    private Jwt createJwt(String issuer, List<String> audience, Object emailVerified) {
        return new Jwt(
            "tokenValue",
            Instant.now(),
            Instant.now().plusSeconds(3600),
            Map.of("alg", "RS256"),
            Map.of(
                "iss", issuer,
                "aud", audience != null ? audience : Collections.emptyList(),
                "sub", "11111111-1111-1111-1111-111111111111",
                "email", "user@example.com",
                "email_verified", emailVerified
            )
        );
    }

    @Test
    void shouldAcceptValidToken() {
        Jwt jwt = createJwt(expectedIssuer, List.of("authenticated"), true);
        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertFalse(result.hasErrors());
    }

    @Test
    void shouldRejectWhenIssuerIsMismatch() {
        Jwt jwt = createJwt("https://invalid-issuer.com", List.of("authenticated"), true);
        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
        assertTrue(result.getErrors().stream().anyMatch(e -> e.getDescription().contains("Invalid token issuer")));
    }

    @Test
    void shouldRejectWhenAudienceDoesNotContainAuthenticated() {
        Jwt jwt = createJwt(expectedIssuer, List.of("other-audience"), true);
        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
        assertTrue(result.getErrors().stream().anyMatch(e -> e.getDescription().contains("Invalid token audience")));
    }

    @Test
    void shouldRejectWhenEmailVerifiedIsFalse() {
        Jwt jwt = createJwt(expectedIssuer, List.of("authenticated"), false);
        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
        assertTrue(result.getErrors().stream().anyMatch(e -> e.getDescription().contains("Email must be verified")));
    }

    @Test
    void shouldRejectWhenEmailVerifiedIsMissing() {
        Jwt jwt = new Jwt(
            "tokenValue",
            Instant.now(),
            Instant.now().plusSeconds(3600),
            Map.of("alg", "RS256"),
            Map.of(
                "iss", expectedIssuer,
                "aud", List.of("authenticated"),
                "sub", "11111111-1111-1111-1111-111111111111"
            )
        );
        OAuth2TokenValidatorResult result = validator.validate(jwt);

        assertTrue(result.hasErrors());
    }
}
