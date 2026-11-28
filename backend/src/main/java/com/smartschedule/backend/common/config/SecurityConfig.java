package com.smartschedule.backend.common.config;

import com.smartschedule.backend.identity.config.JwtAuthenticationConverter;
import com.smartschedule.backend.identity.config.SupabaseJwtProperties;
import com.smartschedule.backend.identity.config.SupabaseJwtValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final CorsConfigurationSource corsConfigurationSource;
    private final JwtAuthenticationConverter jwtAuthenticationConverter;
    private final SupabaseJwtProperties jwtProperties;

    @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri:https://example.supabase.co/auth/v1/.well-known/jwks.json}")
    private String jwkSetUri;

    public SecurityConfig(
        CorsConfigurationSource corsConfigurationSource,
        JwtAuthenticationConverter jwtAuthenticationConverter,
        SupabaseJwtProperties jwtProperties
    ) {
        this.corsConfigurationSource = corsConfigurationSource;
        this.jwtAuthenticationConverter = jwtAuthenticationConverter;
        this.jwtProperties = jwtProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/api/v1/health",
                    "/v3/api-docs/**",
                    "/swagger-ui/**",
                    "/swagger-ui.html",
                    "/api/v1/public/**",
                    "/api/v1/organizations/*/availability"
                ).permitAll()
                .anyRequest().authenticated() // Strict Fail-Closed
            )
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    .jwtAuthenticationConverter(jwtAuthenticationConverter)
                )
            );

        return http.build();
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
            .jwsAlgorithm(SignatureAlgorithm.ES256)
            .build();

        OAuth2TokenValidator<Jwt> defaultValidator = JwtValidators.createDefault();
        OAuth2TokenValidator<Jwt> supabaseValidator = new SupabaseJwtValidator(
            jwtProperties.getIssuer(),
            jwtProperties.getAudience()
        );

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(defaultValidator, supabaseValidator));
        return decoder;
    }
}
