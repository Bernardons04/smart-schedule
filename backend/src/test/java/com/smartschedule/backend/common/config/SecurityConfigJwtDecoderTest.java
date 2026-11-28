package com.smartschedule.backend.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.Curve;
import com.nimbusds.jose.jwk.ECKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.ECKeyGenerator;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.smartschedule.backend.identity.config.SupabaseJwtProperties;
import com.smartschedule.backend.identity.config.SupabaseJwtValidator;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

class SecurityConfigJwtDecoderTest {

    private HttpServer httpServer;
    private ECKey ecJwk;
    private RSAKey rsaJwk;
    private JwtDecoder jwtDecoder;

    private final String expectedIssuer = "https://mvdnidcyofoptzgkwurx.supabase.co/auth/v1";
    private final String expectedAudience = "authenticated";

    @BeforeEach
    void setUp() throws Exception {
        // 1. Gera chave EC legítima na curva P-256 para teste local (offline)
        ecJwk = new ECKeyGenerator(Curve.P_256)
            .keyID("test-ec-kid-1")
            .generate();

        // 2. Gera chave RSA para teste negativo de algoritmo não autorizado
        rsaJwk = new RSAKeyGenerator(2048)
            .keyID("test-rsa-kid-1")
            .generate();

        // Cria o JWKS contendo ambas as chaves públicas
        JWKSet jwkSet = new JWKSet(List.of(ecJwk.toPublicJWK(), rsaJwk.toPublicJWK()));
        byte[] jwkSetBytes = jwkSet.toString().getBytes(StandardCharsets.UTF_8);

        // Servidor HTTP embutido da JVM padrão (100% offline, sem dependência externa)
        httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        httpServer.createContext("/.well-known/jwks.json", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwkSetBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(jwkSetBytes);
            }
        });
        httpServer.start();

        int port = httpServer.getAddress().getPort();
        String jwkSetUri = "http://127.0.0.1:" + port + "/.well-known/jwks.json";

        // 3. Constrói exatamente o decoder com a mesma configuração de SecurityConfig
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri)
            .jwsAlgorithm(SignatureAlgorithm.ES256)
            .build();

        SupabaseJwtProperties properties = new SupabaseJwtProperties();
        properties.setIssuer(expectedIssuer);
        properties.setAudience(expectedAudience);

        OAuth2TokenValidator<Jwt> defaultValidator = JwtValidators.createDefault();
        OAuth2TokenValidator<Jwt> supabaseValidator = new SupabaseJwtValidator(
            properties.getIssuer(),
            properties.getAudience()
        );

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(defaultValidator, supabaseValidator));
        this.jwtDecoder = decoder;
    }

    @AfterEach
    void tearDown() {
        if (httpServer != null) {
            httpServer.stop(0);
        }
    }

    private String createSignedEs256Token(
        String issuer,
        List<String> audience,
        Instant issuedAt,
        Instant expiresAt,
        ECKey signingKey
    ) throws Exception {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.ES256)
            .keyID(signingKey.getKeyID())
            .build();

        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
            .subject("11111111-1111-1111-1111-111111111111")
            .issuer(issuer)
            .audience(audience)
            .issueTime(Date.from(issuedAt))
            .expirationTime(Date.from(expiresAt))
            .claim("email", "owner@example.com")
            .build();

        SignedJWT signedJWT = new SignedJWT(header, claimsSet);
        signedJWT.sign(new ECDSASigner(signingKey));
        return signedJWT.serialize();
    }

    @Test
    @DisplayName("1. JWT assinado com chave EC P-256 e algoritmo ES256 é aceito com sucesso")
    void shouldAcceptValidEs256Token() throws Exception {
        Instant now = Instant.now();
        String token = createSignedEs256Token(
            expectedIssuer,
            List.of(expectedAudience),
            now.minus(5, ChronoUnit.MINUTES),
            now.plus(1, ChronoUnit.HOURS),
            ecJwk
        );

        Jwt decoded = jwtDecoder.decode(token);

        assertThat(decoded).isNotNull();
        assertThat(decoded.getSubject()).isEqualTo("11111111-1111-1111-1111-111111111111");
        assertThat(decoded.getClaimAsString("email")).isEqualTo("owner@example.com");
        assertThat(decoded.getIssuer().toString()).isEqualTo(expectedIssuer);
        assertThat(decoded.getAudience()).contains(expectedAudience);
    }

    @Test
    @DisplayName("2. Token ES256 com assinatura adulterada/inválida é rejeitado")
    void shouldRejectTokenWithInvalidSignature() throws Exception {
        Instant now = Instant.now();
        String validToken = createSignedEs256Token(
            expectedIssuer,
            List.of(expectedAudience),
            now.minus(5, ChronoUnit.MINUTES),
            now.plus(1, ChronoUnit.HOURS),
            ecJwk
        );

        // Corrompe a parte da assinatura (3ª seção do token compact)
        String[] parts = validToken.split("\\.");
        String corruptedSignature = parts[2].substring(0, parts[2].length() - 4) + "XXXX";
        String corruptedToken = parts[0] + "." + parts[1] + "." + corruptedSignature;

        assertThatThrownBy(() -> jwtDecoder.decode(corruptedToken))
            .isInstanceOf(BadJwtException.class);
    }

    @Test
    @DisplayName("3. Token assinado com algoritmo não autorizado (RS256) é estritamente rejeitado")
    void shouldRejectTokenWithUnauthorizedAlgorithmRs256() throws Exception {
        Instant now = Instant.now();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
            .keyID(rsaJwk.getKeyID())
            .build();

        JWTClaimsSet claimsSet = new JWTClaimsSet.Builder()
            .subject("11111111-1111-1111-1111-111111111111")
            .issuer(expectedIssuer)
            .audience(List.of(expectedAudience))
            .issueTime(Date.from(now.minus(5, ChronoUnit.MINUTES)))
            .expirationTime(Date.from(now.plus(1, ChronoUnit.HOURS)))
            .claim("email", "owner@example.com")
            .build();

        SignedJWT signedJWT = new SignedJWT(header, claimsSet);
        signedJWT.sign(new RSASSASigner(rsaJwk));
        String rs256Token = signedJWT.serialize();

        assertThatThrownBy(() -> jwtDecoder.decode(rs256Token))
            .isInstanceOf(BadJwtException.class);
    }

    @Test
    @DisplayName("4. Validação de issuer e audience continua ativa e rejeita tokens divergentes")
    void shouldRejectTokenWithInvalidIssuerOrAudience() throws Exception {
        Instant now = Instant.now();

        // 4a. Issuer divergente
        String wrongIssuerToken = createSignedEs256Token(
            "https://wrong-issuer.supabase.co/auth/v1",
            List.of(expectedAudience),
            now.minus(5, ChronoUnit.MINUTES),
            now.plus(1, ChronoUnit.HOURS),
            ecJwk
        );

        assertThatThrownBy(() -> jwtDecoder.decode(wrongIssuerToken))
            .isInstanceOf(JwtValidationException.class);

        // 4b. Audience divergente
        String wrongAudienceToken = createSignedEs256Token(
            expectedIssuer,
            List.of("wrong-audience"),
            now.minus(5, ChronoUnit.MINUTES),
            now.plus(1, ChronoUnit.HOURS),
            ecJwk
        );

        assertThatThrownBy(() -> jwtDecoder.decode(wrongAudienceToken))
            .isInstanceOf(JwtValidationException.class);
    }

    @Test
    @DisplayName("5. Validação de expiração continua ativa e rejeita tokens expirados")
    void shouldRejectExpiredToken() throws Exception {
        Instant now = Instant.now();
        // Token expirado há 10 minutos
        String expiredToken = createSignedEs256Token(
            expectedIssuer,
            List.of(expectedAudience),
            now.minus(60, ChronoUnit.MINUTES),
            now.minus(10, ChronoUnit.MINUTES),
            ecJwk
        );

        assertThatThrownBy(() -> jwtDecoder.decode(expiredToken))
            .isInstanceOf(JwtValidationException.class);
    }
}
