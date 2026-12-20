package com.polarishb.pabal.security.token;

import com.polarishb.pabal.common.util.Sha256;
import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.properties.RefreshTokenReplayProperties;
import com.polarishb.pabal.security.time.ClockPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 회전 흐름에서 저장소, 캐시, 시계, 트랜잭션을 부르는 순서와 횟수를 고정한다.
 */
class RefreshTokenRotationFlowTest {

    private static final Instant NOW = Instant.parse("2026-04-02T12:00:00Z");
    private static final Duration GRACE_PERIOD = Duration.ofSeconds(3);
    private static final Duration REQUEST_TTL = Duration.ofSeconds(30);
    private static final UUID CURRENT_ID = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    private static final UUID REPLACEMENT_ID = UUID.fromString("018f0000-0000-7000-8000-000000000002");
    private static final UUID TENANT_ID = UUID.fromString("018f0000-0000-7000-8000-000000000100");
    private static final UUID USER_ID = UUID.fromString("018f0000-0000-7000-8000-000000000200");
    private static final String RAW_TOKEN = "c".repeat(43);
    private static final String TOKEN_HASH = Sha256.hex(RAW_TOKEN);
    private static final IssuedTokenPair CACHED = cachedPair("n".repeat(43));
    private static final String CACHED_HASH = Sha256.hex(CACHED.refreshToken());

    // 129자
    private static final String TOO_LONG_REQUEST_ID =
            "rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr"
                    + "rrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrrr"
                    + "r";

    private final PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
    private final RefreshTokenStore store = mock(RefreshTokenStore.class);
    private final RefreshTokenReplayCache cache = mock(RefreshTokenReplayCache.class);
    private final ClockPort clock = mock(ClockPort.class);
    private final JwtEncoder encoder = mock(JwtEncoder.class);
    private final InOrder order = inOrder(transactionManager, store, cache, clock, encoder);

    private final RefreshTokenService service = service();

    @BeforeEach
    void setUp() {
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(clock.now()).thenReturn(NOW);
        when(encoder.encode(any())).thenAnswer(invocation -> {
            JwtEncoderParameters parameters = invocation.getArgument(0);
            return new Jwt(
                    "access-token",
                    parameters.getClaims().getIssuedAt(),
                    parameters.getClaims().getExpiresAt(),
                    Map.of("alg", "HS256"),
                    parameters.getClaims().getClaims()
            );
        });
    }

    @Test
    void rotation_writes_replay_cache_last_and_before_commit() {
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(activeToken(CURRENT_ID, TOKEN_HASH)));
        when(store.markUsedAndRevoke(eq(CURRENT_ID), any(), eq(NOW))).thenReturn(true);

        IssuedTokenPair rotated = service.refresh(RAW_TOKEN, "request-1");

        order.verify(transactionManager).getTransaction(any());
        order.verify(cache).findByRequest(TOKEN_HASH, "request-1");
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(clock).now();
        RefreshTokenRecord next = verifySavedToken();
        order.verify(store).markUsedAndRevoke(CURRENT_ID, next.id(), NOW);
        order.verify(encoder).encode(any());
        order.verify(cache).saveByUsedToken(CURRENT_ID, rotated, GRACE_PERIOD);
        order.verify(cache).saveByRequest(TOKEN_HASH, "request-1", rotated, REQUEST_TTL);
        order.verify(transactionManager).commit(any());
        order.verifyNoMoreInteractions();
        assertThat(next.tokenHash()).isEqualTo(Sha256.hex(rotated.refreshToken()));
    }

    @Test
    void access_token_is_encoded_before_refresh_token_is_saved_on_first_issue() {
        JwtAuthorityClaims claims = JwtAuthorityClaims.of(List.of("a", "b"), List.of("role"), List.of("permission"));

        service.issueTokenPair(USER_ID, TENANT_ID, "subject", claims);

        ArgumentCaptor<JwtEncoderParameters> parameters = ArgumentCaptor.forClass(JwtEncoderParameters.class);
        order.verify(clock).now();
        order.verify(encoder).encode(parameters.capture());
        order.verify(store).save(any());
        order.verifyNoMoreInteractions();
        assertThat(parameters.getValue().getJwsHeader().getHeaders()).isEqualTo(Map.of("alg", MacAlgorithm.HS256));
        // 최소와 최대 TTL이 같으면 임의 값 없이 그 TTL을 쓴다.
        assertThat(parameters.getValue().getClaims().getClaims()).isEqualTo(Map.ofEntries(
                Map.entry("iss", "local-dev"),
                Map.entry("sub", "subject"),
                Map.entry("iat", NOW),
                Map.entry("exp", NOW.plus(Duration.ofMinutes(60))),
                Map.entry("aud", List.of("pabal-api")),
                Map.entry("uid", USER_ID.toString()),
                Map.entry("tenant_id", TENANT_ID.toString()),
                Map.entry("preferred_username", "subject"),
                Map.entry("scope", "a b"),
                Map.entry("roles", List.of("role")),
                Map.entry("permissions", List.of("permission"))
        ));
    }

    @Test
    void malformed_token_is_rejected_before_replay_lookup() {
        assertThatThrownBy(() -> service.refresh("short", "request-1"))
                .isExactlyInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token format");

        verifyNoInteractions(store, cache, clock);
        verify(transactionManager).rollback(any());
    }

    @Test
    void request_replay_returns_before_current_token_lookup() {
        when(cache.findByRequest(TOKEN_HASH, "request-1")).thenReturn(Optional.of(CACHED));
        when(store.findByTokenHash(CACHED_HASH)).thenReturn(Optional.of(activeToken(REPLACEMENT_ID, CACHED_HASH)));

        assertThat(service.refresh(RAW_TOKEN, "request-1")).isEqualTo(CACHED);

        order.verify(transactionManager).getTransaction(any());
        order.verify(cache).findByRequest(TOKEN_HASH, "request-1");
        order.verify(clock).now();
        order.verify(store).findByTokenHash(CACHED_HASH);
        order.verify(transactionManager).commit(any());
        order.verifyNoMoreInteractions();
    }

    @Test
    void cached_pair_missing_from_store_is_ignored_and_rotation_continues() {
        when(cache.findByRequest(TOKEN_HASH, "request-1")).thenReturn(Optional.of(CACHED));
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(activeToken(CURRENT_ID, TOKEN_HASH)));
        when(store.markUsedAndRevoke(eq(CURRENT_ID), any(), eq(NOW))).thenReturn(true);

        IssuedTokenPair rotated = service.refresh(RAW_TOKEN, "request-1");

        assertThat(rotated.refreshToken()).isNotEqualTo(CACHED.refreshToken());
        order.verify(cache).findByRequest(TOKEN_HASH, "request-1");
        order.verify(clock).now();
        order.verify(store).findByTokenHash(CACHED_HASH);
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(clock).now();
        order.verify(store).save(any());
    }

    @Test
    void cached_pair_with_malformed_refresh_token_is_rejected() {
        when(cache.findByRequest(TOKEN_HASH, "request-1")).thenReturn(Optional.of(cachedPair("broken")));

        assertThatThrownBy(() -> service.refresh(RAW_TOKEN, "request-1"))
                .isExactlyInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Invalid refresh token format");

        verifyNoInteractions(store);
    }

    @Test
    void grace_replay_at_last_allowed_instant_is_checked_in_store_and_saved_for_request() {
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(usedToken(NOW.minus(GRACE_PERIOD))));
        when(cache.findByUsedToken(CURRENT_ID)).thenReturn(Optional.of(CACHED));
        when(store.findByTokenHash(CACHED_HASH)).thenReturn(Optional.of(activeToken(REPLACEMENT_ID, CACHED_HASH)));

        assertThat(service.refresh(RAW_TOKEN, "request-2")).isEqualTo(CACHED);

        order.verify(transactionManager).getTransaction(any());
        order.verify(cache).findByRequest(TOKEN_HASH, "request-2");
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(clock).now();
        order.verify(cache).findByUsedToken(CURRENT_ID);
        order.verify(store).findByTokenHash(CACHED_HASH);
        order.verify(cache).saveByRequest(TOKEN_HASH, "request-2", CACHED, REQUEST_TTL);
        order.verify(transactionManager).commit(any());
        order.verifyNoMoreInteractions();
    }

    @Test
    void reuse_after_grace_rolls_back_before_revoking_family_in_second_transaction() {
        Instant revokedAt = NOW.plusSeconds(1);
        when(clock.now()).thenReturn(NOW, revokedAt);
        when(store.findByTokenHash(TOKEN_HASH))
                .thenReturn(Optional.of(usedToken(NOW.minus(GRACE_PERIOD).minusNanos(1))));

        assertThatThrownBy(() -> service.refresh(RAW_TOKEN))
                .isExactlyInstanceOf(RefreshTokenReuseException.class)
                .hasMessage("Refresh token is expired or revoked");

        order.verify(transactionManager).getTransaction(any());
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(clock).now();
        order.verify(transactionManager).rollback(any());
        order.verify(transactionManager).getTransaction(any());
        order.verify(clock).now();
        order.verify(store).revokeTokenFamily(CURRENT_ID, revokedAt);
        order.verify(transactionManager).commit(any());
        order.verifyNoMoreInteractions();
    }

    @Test
    void explicitly_revoked_token_is_invalid_but_not_reuse() {
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(token(CURRENT_ID, TOKEN_HASH, null, NOW, null)));

        assertThatThrownBy(() -> service.refresh(RAW_TOKEN))
                .isExactlyInstanceOf(InvalidRefreshTokenException.class)
                .hasMessage("Refresh token is expired or revoked");

        verifyNoInteractions(cache);
        verify(store, never()).revokeTokenFamily(any(), any());
    }

    @Test
    void lost_race_revokes_preissued_token_then_replays_winner_without_new_access_token() {
        when(store.findByTokenHash(TOKEN_HASH))
                .thenReturn(Optional.of(activeToken(CURRENT_ID, TOKEN_HASH)))
                .thenReturn(Optional.of(usedToken(NOW)));
        when(cache.findByUsedToken(CURRENT_ID)).thenReturn(Optional.of(CACHED));
        when(store.findByTokenHash(CACHED_HASH)).thenReturn(Optional.of(activeToken(REPLACEMENT_ID, CACHED_HASH)));

        assertThat(service.refresh(RAW_TOKEN, "request-2")).isEqualTo(CACHED);

        order.verify(transactionManager).getTransaction(any());
        order.verify(cache).findByRequest(TOKEN_HASH, "request-2");
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(clock).now();
        RefreshTokenRecord next = verifySavedToken();
        order.verify(store).markUsedAndRevoke(CURRENT_ID, next.id(), NOW);
        order.verify(store).revoke(next.id(), null, NOW);
        order.verify(store).findByTokenHash(TOKEN_HASH);
        order.verify(cache).findByUsedToken(CURRENT_ID);
        order.verify(store).findByTokenHash(CACHED_HASH);
        order.verify(cache).saveByRequest(TOKEN_HASH, "request-2", CACHED, REQUEST_TTL);
        order.verify(transactionManager).commit(any());
        order.verifyNoMoreInteractions();
    }

    @Test
    void mark_used_failure_is_rethrown_after_best_effort_revoke_of_preissued_token() {
        IllegalStateException failure = new IllegalStateException("mark failed");
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(activeToken(CURRENT_ID, TOKEN_HASH)));
        when(store.markUsedAndRevoke(any(), any(), any())).thenThrow(failure);
        doThrow(new IllegalStateException("cleanup failed")).when(store).revoke(any(), any(), any());

        assertThatThrownBy(() -> service.refresh(RAW_TOKEN)).isSameAs(failure);

        RefreshTokenRecord next = verifySavedToken();
        order.verify(store).markUsedAndRevoke(CURRENT_ID, next.id(), NOW);
        order.verify(store).revoke(next.id(), null, NOW);
        order.verify(transactionManager).rollback(any());
        order.verifyNoMoreInteractions();
    }

    @Test
    void request_id_is_trimmed_and_accepted_up_to_max_length() {
        String longest = "r".repeat(128);

        assertThatThrownBy(() -> service.refresh(RAW_TOKEN, "  " + longest + " "))
                .hasMessage("Refresh token was not found");

        verify(cache).findByRequest(TOKEN_HASH, longest);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "request\n1", "request\u00001", TOO_LONG_REQUEST_ID})
    void unusable_request_id_skips_request_cache(String requestId) {
        when(store.findByTokenHash(TOKEN_HASH)).thenReturn(Optional.of(activeToken(CURRENT_ID, TOKEN_HASH)));
        when(store.markUsedAndRevoke(eq(CURRENT_ID), any(), eq(NOW))).thenReturn(true);

        IssuedTokenPair rotated = service.refresh(RAW_TOKEN, requestId);

        verify(cache).saveByUsedToken(CURRENT_ID, rotated, GRACE_PERIOD);
        verify(cache, never()).findByRequest(any(), any());
        verify(cache, never()).saveByRequest(any(), any(), any(), any());
    }

    private RefreshTokenRecord verifySavedToken() {
        ArgumentCaptor<RefreshTokenRecord> saved = ArgumentCaptor.forClass(RefreshTokenRecord.class);
        order.verify(store).save(saved.capture());
        return saved.getValue();
    }

    private RefreshTokenService service() {
        JwtSecurityProperties jwtProperties = new JwtSecurityProperties(
                "local-dev",
                "pabal-api",
                "uid",
                "tenant_id",
                "preferred_username",
                Duration.ofSeconds(30),
                Duration.ofMinutes(60),
                Duration.ofMinutes(60),
                Duration.ofDays(7)
        );
        return new RefreshTokenService(
                jwtProperties,
                new AccessTokenIssuer(jwtProperties, encoder),
                store,
                new RefreshTokenReplayPolicy(
                        new RefreshTokenReplayProperties(GRACE_PERIOD, REQUEST_TTL),
                        cache,
                        store,
                        clock
                ),
                clock,
                new TransactionTemplate(transactionManager)
        );
    }

    private static IssuedTokenPair cachedPair(String refreshToken) {
        return new IssuedTokenPair(
                "Bearer",
                "cached-access-token",
                NOW.plus(Duration.ofMinutes(60)),
                refreshToken,
                NOW.plus(Duration.ofDays(7))
        );
    }

    private static RefreshTokenRecord activeToken(UUID id, String tokenHash) {
        return token(id, tokenHash, null, null, null);
    }

    private static RefreshTokenRecord usedToken(Instant usedAt) {
        return token(CURRENT_ID, TOKEN_HASH, usedAt, usedAt, REPLACEMENT_ID);
    }

    private static RefreshTokenRecord token(
            UUID id,
            String tokenHash,
            Instant usedAt,
            Instant revokedAt,
            UUID replacedByTokenId
    ) {
        return new RefreshTokenRecord(
                id,
                tokenHash,
                TENANT_ID,
                USER_ID,
                "subject",
                JwtAuthorityClaims.empty(),
                NOW.minus(Duration.ofHours(1)),
                usedAt,
                NOW.plus(Duration.ofDays(6)),
                revokedAt,
                replacedByTokenId
        );
    }
}
