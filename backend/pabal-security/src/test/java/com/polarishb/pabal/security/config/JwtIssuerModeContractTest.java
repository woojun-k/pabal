package com.polarishb.pabal.security.config;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.polarishb.pabal.security.dev.LocalDevTokenController;
import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.properties.RefreshTokenReplayProperties;
import com.polarishb.pabal.security.time.ClockPort;
import com.polarishb.pabal.security.time.SystemSecurityClockAdapter;
import com.polarishb.pabal.security.token.IssuedTokenPair;
import com.polarishb.pabal.security.token.JdbcRefreshTokenStore;
import com.polarishb.pabal.security.token.JwtAuthorityClaims;
import com.polarishb.pabal.security.token.RedisRefreshTokenReplayCache;
import com.polarishb.pabal.security.token.RefreshTokenController;
import com.polarishb.pabal.security.token.RefreshTokenIssuanceCondition;
import com.polarishb.pabal.security.token.RefreshTokenRecord;
import com.polarishb.pabal.security.token.RefreshTokenReplayCache;
import com.polarishb.pabal.security.token.RefreshTokenService;
import com.polarishb.pabal.security.token.RefreshTokenStore;
import com.polarishb.pabal.security.token.UserRefreshTokenRevoker;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class JwtIssuerModeContractTest {

    private static final String REFRESH_PATH = "/api/v1/auth/tokens/refresh";
    private static final String REVOKE_PATH = "/api/v1/auth/tokens/revoke";
    private static final String DEV_TOKEN_PATH = "/dev/token";
    private static final String UNREACHABLE_ISSUER = "http://127.0.0.1:1/unreachable-idp";
    private static final String INTERNAL_ISSUER = "https://issuer.example.test";
    private static final String SIGNING_MATERIAL = "contract-defined-internal-issuer-signing-material";
    private static final String PREVIOUS_SIGNING_MATERIAL = "contract-defined-previous-internal-signing-material";
    private static final String KNOWN_PLACEHOLDER = "0123456789".repeat(3) + "01";
    private static final Instant NOW = Instant.parse("2026-04-02T12:00:00Z");
    private static final UUID USER_ID = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    private static final UUID TENANT_ID = UUID.fromString("018f0000-0000-7000-8000-000000000100");

    private static HttpServer identityProvider;
    private static RSAKey identityProviderKey;
    private static String identityProviderIssuer;

    private final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withUserConfiguration(SecurityModuleContext.class, InMemoryTokenStorageContext.class)
            .withPropertyValues(
                    "pabal.security.jwt.audience=pabal-api",
                    "pabal.security.jwt.user-id-claim=uid",
                    "pabal.security.jwt.tenant-id-claim=tenant_id",
                    "pabal.security.jwt.principal-claim=sub",
                    "pabal.security.jwt.clock-skew=30s",
                    "pabal.security.jwt.access-token-min-ttl=60m",
                    "pabal.security.jwt.access-token-max-ttl=90m",
                    "pabal.security.jwt.refresh-token-ttl=7d",
                    "pabal.security.refresh-token.reuse-grace-period=3s",
                    "pabal.security.refresh-token.request-idempotency-ttl=30s",
                    "pabal.websocket.endpoint.path=/ws"
            );

    @BeforeAll
    static void startIdentityProvider() throws IOException, JOSEException {
        identityProviderKey = new RSAKeyGenerator(2048).keyID("idp-rs256").generate();
        identityProvider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identityProviderIssuer = "http://127.0.0.1:" + identityProvider.getAddress().getPort() + "/idp";
        String discovery = """
                {"issuer":"%s","jwks_uri":"%s/jwks","subject_types_supported":["public"],"id_token_signing_alg_values_supported":["RS256"]}
                """.formatted(identityProviderIssuer, identityProviderIssuer);
        String jwks = new JWKSet(identityProviderKey.toPublicJWK()).toString();
        identityProvider.createContext("/idp/.well-known/openid-configuration", exchange -> respond(exchange, discovery));
        identityProvider.createContext("/idp/jwks", exchange -> respond(exchange, jwks));
        identityProvider.start();
    }

    @AfterAll
    static void stopIdentityProvider() {
        identityProvider.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void external_idp_mode_validates_idp_tokens_and_registers_no_pabal_managed_issuance(String profile) {
        externalIdpMode(profile, identityProviderIssuer).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(JwtDecoder.class);
            assertThat(context)
                    .doesNotHaveBean(JwtEncoder.class)
                    .doesNotHaveBean(RefreshTokenService.class)
                    .doesNotHaveBean(RefreshTokenController.class)
                    .doesNotHaveBean(JdbcRefreshTokenStore.class)
                    .doesNotHaveBean(RedisRefreshTokenReplayCache.class)
                    .doesNotHaveBean(LocalDevTokenController.class)
                    .doesNotHaveBean(InternalJwtIssuerConfig.class)
                    .doesNotHaveBean(LocalJwtConfig.class);
            assertThat(mappedPaths(context)).doesNotContain(REFRESH_PATH, REVOKE_PATH, DEV_TOKEN_PATH);

            Jwt decoded = context.getBean(JwtDecoder.class).decode(identityProviderToken(identityProviderIssuer));
            assertThat(decoded.getClaimAsString("uid")).isEqualTo(USER_ID.toString());
            assertThat(decoded.getClaimAsString("tenant_id")).isEqualTo(TENANT_ID.toString());

            assertThat(context.getBean(UserRefreshTokenRevoker.class).revokeUserTokens(TENANT_ID, USER_ID))
                    .isFalse();
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void external_idp_mode_rejects_tokens_signed_by_another_issuer_or_key(String profile) {
        externalIdpMode(profile, identityProviderIssuer).run(context -> {
            JwtDecoder decoder = context.getBean(JwtDecoder.class);

            assertThatThrownBy(() -> decoder.decode(identityProviderToken("https://other-issuer.example.test")))
                    .isInstanceOf(JwtException.class);
            assertThatThrownBy(() -> decoder.decode(internalToken(SIGNING_MATERIAL, "pabal-internal-hs256", NOW)))
                    .isInstanceOf(JwtException.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void external_idp_mode_leaves_token_endpoints_and_dev_token_unauthenticated(String profile) {
        externalIdpMode(profile, identityProviderIssuer).run(context -> {
            MockMvc mockMvc = mockMvc(context);

            mockMvc.perform(post(REFRESH_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + "a".repeat(43) + "\"}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(post(REVOKE_PATH)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + "a".repeat(43) + "\"}"))
                    .andExpect(status().isUnauthorized());
            mockMvc.perform(get(DEV_TOKEN_PATH)
                            .param("userId", USER_ID.toString())
                            .param("tenantId", TENANT_ID.toString()))
                    .andExpect(status().isUnauthorized());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void external_idp_mode_fails_startup_when_idp_is_unreachable(String profile) {
        externalIdpMode(profile, UNREACHABLE_ISSUER).run(context -> assertThat(context).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_without_signing_material_fails_startup(String profile) {
        internalIssuerMode(profile).run(context -> assertStartupFailure(
                context,
                "pabal.security.jwt.internal-issuer.signing-material must be configured"
        ));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_short_signing_material_fails_startup(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=" + "s".repeat(31))
                .run(context -> assertStartupFailure(context, "at least 32 bytes"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_documented_placeholder_fails_startup(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=" + KNOWN_PLACEHOLDER)
                .run(context -> assertStartupFailure(context, "documented example placeholder"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_invalid_base64_signing_material_fails_startup(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=base64:not*base64")
                .run(context -> assertStartupFailure(context, "invalid base64"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_short_base64_signing_material_fails_startup(String profile) {
        String shortKey = Base64.getEncoder().encodeToString(new byte[31]);
        internalIssuerMode(profile)
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=base64:" + shortKey)
                .run(context -> assertStartupFailure(context, "at least 32 bytes"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_invalid_previous_verification_key_fails_startup(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL,
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].key-id=previous",
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].material=too-short"
                )
                .run(context -> assertStartupFailure(
                        context,
                        "previous-verification-keys[0].material must contain at least 32 bytes"
                ));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_with_duplicate_key_id_fails_startup(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-key-id=current",
                        "pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL,
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].key-id=current",
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].material=" + PREVIOUS_SIGNING_MATERIAL
                )
                .run(context -> assertStartupFailure(context, "duplicates another internal issuer signing key id"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_registers_issuance_with_matching_encoder_and_decoder(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-key-id=current",
                        "pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context)
                            .hasSingleBean(JwtEncoder.class)
                            .hasSingleBean(JwtDecoder.class)
                            .hasSingleBean(RefreshTokenService.class)
                            .hasSingleBean(RefreshTokenController.class)
                            .hasSingleBean(JdbcRefreshTokenStore.class)
                            .hasSingleBean(RedisRefreshTokenReplayCache.class)
                            .doesNotHaveBean(IssuerJwtDecoderConfig.class)
                            .doesNotHaveBean(LocalJwtConfig.class);
                    assertThat(mappedPaths(context)).contains(REFRESH_PATH, REVOKE_PATH);

                    IssuedTokenPair tokenPair = context.getBean(RefreshTokenService.class).issueTokenPair(
                            USER_ID,
                            TENANT_ID,
                            "internal-subject",
                            JwtAuthorityClaims.of(List.of("messenger:channel:create"), List.of("tenant_admin"), List.of())
                    );
                    Jwt decoded = context.getBean(JwtDecoder.class).decode(tokenPair.accessToken());
                    assertThat(decoded.getHeaders()).containsEntry("kid", "current");
                    assertThat(decoded.getIssuer().toString()).isEqualTo(INTERNAL_ISSUER);
                    assertThat(decoded.getAudience()).containsExactly("pabal-api");
                    assertThat(decoded.getClaimAsString("uid")).isEqualTo(USER_ID.toString());
                    assertThat(decoded.getClaimAsString("tenant_id")).isEqualTo(TENANT_ID.toString());
                    assertThat(decoded.getSubject()).isEqualTo("internal-subject");

                    assertThat(context.getBean(UserRefreshTokenRevoker.class).revokeUserTokens(TENANT_ID, USER_ID))
                            .isTrue();
                    assertThat(context.getBean(InMemoryRefreshTokenStore.class).revokedUsers)
                            .containsExactly(TENANT_ID + ":" + USER_ID);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_permits_token_endpoints_without_access_token(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL)
                .run(context -> mockMvc(context)
                        .perform(post(REVOKE_PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"refreshToken\":\"" + "a".repeat(43) + "\"}"))
                        .andExpect(status().isNoContent()));
    }

    @Test
    void test_profile_internal_issuer_mode_serves_dev_token_signed_by_internal_issuer() {
        internalIssuerMode("test")
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL)
                .run(context -> {
                    assertThat(context).hasSingleBean(LocalDevTokenController.class);
                    String response = mockMvc(context)
                            .perform(get(DEV_TOKEN_PATH)
                                    .param("userId", USER_ID.toString())
                                    .param("tenantId", TENANT_ID.toString()))
                            .andExpect(status().isOk())
                            .andReturn()
                            .getResponse()
                            .getContentAsString();
                    String accessToken = JsonMapper.builder().build().readTree(response).get("accessToken").asString();

                    Jwt decoded = context.getBean(JwtDecoder.class).decode(accessToken);
                    assertThat(decoded.getClaimAsString("uid")).isEqualTo(USER_ID.toString());
                });
    }

    @Test
    void prod_profile_internal_issuer_mode_never_serves_dev_token() {
        internalIssuerMode("prod")
                .withPropertyValues("pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL)
                .run(context -> {
                    assertThat(context).doesNotHaveBean(LocalDevTokenController.class);
                    assertThat(mappedPaths(context)).doesNotContain(DEV_TOKEN_PATH);
                    mockMvc(context)
                            .perform(get(DEV_TOKEN_PATH)
                                    .param("userId", USER_ID.toString())
                                    .param("tenantId", TENANT_ID.toString()))
                            .andExpect(status().isUnauthorized());
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_accepts_base64_signing_material(String profile) {
        String encodedKey = Base64.getEncoder().encodeToString(SIGNING_MATERIAL.getBytes(StandardCharsets.UTF_8));
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-key-id=current",
                        "pabal.security.jwt.internal-issuer.signing-material=base64:" + encodedKey
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Jwt decoded = context.getBean(JwtDecoder.class).decode(internalToken(SIGNING_MATERIAL, "current", NOW));
                    assertThat(decoded.getClaimAsString("uid")).isEqualTo(USER_ID.toString());
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_rotation_keeps_previous_keys_verifiable_and_rejects_unknown_keys(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-key-id=current",
                        "pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL,
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].key-id=previous",
                        "pabal.security.jwt.internal-issuer.previous-verification-keys[0].material=" + PREVIOUS_SIGNING_MATERIAL
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    JwtDecoder decoder = context.getBean(JwtDecoder.class);

                    IssuedTokenPair tokenPair = context.getBean(RefreshTokenService.class).issueTokenPair(
                            USER_ID,
                            TENANT_ID,
                            "rotation-subject",
                            JwtAuthorityClaims.of(List.of(), List.of(), List.of())
                    );
                    assertThat(decoder.decode(tokenPair.accessToken()).getHeaders()).containsEntry("kid", "current");
                    assertThat(decoder.decode(internalToken(PREVIOUS_SIGNING_MATERIAL, "previous", NOW)).getSubject())
                            .isEqualTo(USER_ID.toString());

                    assertThatThrownBy(() -> decoder.decode(internalToken(
                            "retired-key-that-is-no-longer-configured-for-verification",
                            "retired",
                            NOW
                    ))).isInstanceOf(JwtException.class);
                    assertThatThrownBy(() -> decoder.decode(internalToken(PREVIOUS_SIGNING_MATERIAL, "current", NOW)))
                            .isInstanceOf(JwtException.class);
                });
    }

    @ParameterizedTest
    @ValueSource(strings = {"test", "prod"})
    void internal_issuer_mode_rejects_expired_tokens_using_security_clock(String profile) {
        internalIssuerMode(profile)
                .withPropertyValues(
                        "pabal.security.jwt.internal-issuer.signing-key-id=current",
                        "pabal.security.jwt.internal-issuer.signing-material=" + SIGNING_MATERIAL
                )
                .run(context -> assertThatThrownBy(() -> context.getBean(JwtDecoder.class)
                        .decode(internalToken(SIGNING_MATERIAL, "current", NOW.minus(Duration.ofHours(2)))))
                        .isInstanceOf(JwtException.class));
    }

    @Test
    void local_profile_keeps_local_issuer_regardless_of_internal_issuer_switch() {
        contextRunner
                .withPropertyValues(
                        "spring.profiles.active=local",
                        "pabal.security.jwt.issuer-uri=" + UNREACHABLE_ISSUER,
                        "pabal.security.jwt.internal-issuer.enabled=false"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context)
                            .hasSingleBean(LocalJwtConfig.class)
                            .hasSingleBean(JwtEncoder.class)
                            .hasSingleBean(JwtDecoder.class)
                            .hasSingleBean(RefreshTokenService.class)
                            .hasSingleBean(LocalDevTokenController.class)
                            .doesNotHaveBean(IssuerJwtDecoderConfig.class)
                            .doesNotHaveBean(InternalJwtIssuerConfig.class);
                    assertThat(mappedPaths(context)).contains(REFRESH_PATH, REVOKE_PATH, DEV_TOKEN_PATH);
                });
    }

    private WebApplicationContextRunner externalIdpMode(String profile, String issuer) {
        return contextRunner.withPropertyValues(
                "spring.profiles.active=" + profile,
                "pabal.security.jwt.issuer-uri=" + issuer,
                "pabal.security.jwt.internal-issuer.enabled=false"
        );
    }

    private WebApplicationContextRunner internalIssuerMode(String profile) {
        return contextRunner.withPropertyValues(
                "spring.profiles.active=" + profile,
                "pabal.security.jwt.issuer-uri=" + INTERNAL_ISSUER,
                "pabal.security.jwt.internal-issuer.enabled=true"
        );
    }

    private static void assertStartupFailure(AssertableWebApplicationContext context, String message) {
        assertThat(context).hasFailed();
        Throwable failure = context.getStartupFailure();
        while (failure != null && !(failure instanceof IllegalStateException)) {
            failure = failure.getCause();
        }
        assertThat(failure)
                .as("startup failure chain should contain an IllegalStateException")
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(message);
    }

    private static MockMvc mockMvc(AssertableWebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static List<String> mappedPaths(AssertableWebApplicationContext context) {
        return context.getBean(RequestMappingHandlerMapping.class).getHandlerMethods().keySet().stream()
                .map(RequestMappingInfo::getPathPatternsCondition)
                .filter(Objects::nonNull)
                .flatMap(condition -> condition.getPatternValues().stream())
                .toList();
    }

    private static String identityProviderToken(String issuer) throws JOSEException {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject(USER_ID.toString())
                .audience("pabal-api")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(Duration.ofMinutes(5))))
                .claim("uid", USER_ID.toString())
                .claim("tenant_id", TENANT_ID.toString())
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(identityProviderKey.getKeyID()).build(),
                claims
        );
        jwt.sign(new RSASSASigner(identityProviderKey));
        return jwt.serialize();
    }

    private static String internalToken(String material, String keyId, Instant issuedAt) {
        OctetSequenceKey key = new OctetSequenceKey.Builder(material.getBytes(StandardCharsets.UTF_8))
                .keyID(keyId)
                .build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(INTERNAL_ISSUER)
                .subject(USER_ID.toString())
                .audience(List.of("pabal-api"))
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(Duration.ofMinutes(60)))
                .claim("uid", USER_ID.toString())
                .claim("tenant_id", TENANT_ID.toString())
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties({
            JwtSecurityProperties.class,
            RefreshTokenReplayProperties.class,
            WebsocketEndpointProperties.class
    })
    @ComponentScan(
            basePackages = "com.polarishb.pabal.security",
            excludeFilters = {
                    @ComponentScan.Filter(type = FilterType.ASSIGNABLE_TYPE, classes = SystemSecurityClockAdapter.class),
                    @ComponentScan.Filter(type = FilterType.REGEX, pattern = ".*Test(\\$.*)?")
            }
    )
    static class SecurityModuleContext {

        @Bean
        DataSource dataSource() {
            return mock(DataSource.class);
        }

        @Bean
        JsonMapper jsonMapper() {
            return JsonMapper.builder().build();
        }

        @Bean
        ClockPort clockPort() {
            return () -> NOW;
        }
    }

    @Configuration
    @Conditional(RefreshTokenIssuanceCondition.class)
    static class InMemoryTokenStorageContext {

        @Bean
        TransactionOperations transactionOperations() {
            return TransactionOperations.withoutTransaction();
        }

        @Bean
        @Primary
        InMemoryRefreshTokenStore inMemoryRefreshTokenStore() {
            return new InMemoryRefreshTokenStore();
        }

        @Bean
        @Primary
        RefreshTokenReplayCache noopRefreshTokenReplayCache() {
            return new NoopRefreshTokenReplayCache();
        }
    }

    static final class InMemoryRefreshTokenStore implements RefreshTokenStore {

        private final List<String> revokedUsers = new CopyOnWriteArrayList<>();

        @Override
        public void save(RefreshTokenRecord token) {
        }

        @Override
        public Optional<RefreshTokenRecord> findByTokenHash(String tokenHash) {
            return Optional.empty();
        }

        @Override
        public boolean markUsedAndRevoke(UUID tokenId, UUID replacedByTokenId, Instant usedAt) {
            return false;
        }

        @Override
        public boolean revoke(UUID tokenId, UUID replacedByTokenId, Instant revokedAt) {
            return false;
        }

        @Override
        public void revokeTokenFamily(UUID rootTokenId, Instant revokedAt) {
        }

        @Override
        public void revokeUserTokens(UUID tenantId, UUID userId, Instant revokedAt) {
            revokedUsers.add(tenantId + ":" + userId);
        }
    }

    private static final class NoopRefreshTokenReplayCache implements RefreshTokenReplayCache {

        @Override
        public Optional<IssuedTokenPair> findByRequest(String refreshTokenHash, String requestId) {
            return Optional.empty();
        }

        @Override
        public void saveByRequest(String refreshTokenHash, String requestId, IssuedTokenPair tokenPair, Duration ttl) {
        }

        @Override
        public Optional<IssuedTokenPair> findByUsedToken(UUID tokenId) {
            return Optional.empty();
        }

        @Override
        public void saveByUsedToken(UUID tokenId, IssuedTokenPair tokenPair, Duration ttl) {
        }
    }
}
