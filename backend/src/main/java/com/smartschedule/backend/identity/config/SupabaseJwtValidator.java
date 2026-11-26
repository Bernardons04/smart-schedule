package com.smartschedule.backend.identity.config;

import java.util.List;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

public class SupabaseJwtValidator implements OAuth2TokenValidator<Jwt> {

    private final String expectedIssuer;
    private final String expectedAudience;

    public SupabaseJwtValidator(String expectedIssuer, String expectedAudience) {
        this.expectedIssuer = expectedIssuer;
        this.expectedAudience = expectedAudience;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        // 1. Validate issuer
        if (expectedIssuer != null && !expectedIssuer.isBlank()) {
            if (jwt.getIssuer() == null || !expectedIssuer.equals(jwt.getIssuer().toString())) {
                OAuth2Error error = new OAuth2Error(
                    OAuth2ErrorCodes.INVALID_TOKEN,
                    "Invalid token issuer",
                    null
                );
                return OAuth2TokenValidatorResult.failure(error);
            }
        }

        // 2. Validate audience contains "authenticated"
        List<String> audience = jwt.getAudience();
        if (audience == null || !audience.contains(expectedAudience)) {
            OAuth2Error error = new OAuth2Error(
                OAuth2ErrorCodes.INVALID_TOKEN,
                "Invalid token audience: must contain " + expectedAudience,
                null
            );
            return OAuth2TokenValidatorResult.failure(error);
        }

        // 3. Validate top-level email_verified claim is strictly true
        Object emailVerifiedClaim = jwt.getClaim("email_verified");
        boolean isEmailVerified = Boolean.TRUE.equals(emailVerifiedClaim) || "true".equalsIgnoreCase(String.valueOf(emailVerifiedClaim));
        if (!isEmailVerified) {
            OAuth2Error error = new OAuth2Error(
                OAuth2ErrorCodes.INVALID_TOKEN,
                "Email must be verified to authenticate",
                null
            );
            return OAuth2TokenValidatorResult.failure(error);
        }

        return OAuth2TokenValidatorResult.success();
    }
}
