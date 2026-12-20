package com.polarishb.pabal.security.token;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.properties.RefreshTokenReplayProperties;
import com.polarishb.pabal.security.time.ClockPort;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefreshTokenFamilyRevocationTransactionTest {

    private static final Instant NOW = Instant.parse("2026-04-02T12:00:00Z");
    private static final UUID TENANT_ID = UUID.fromString("018f0000-0000-7000-8000-000000000100");
    private static final UUID USER_ID = UUID.fromString("018f0000-0000-7000-8000-000000000001");
    private static final String REUSED_RAW_TOKEN = "r".repeat(43);

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TransactionalRefreshTokenContext.class)
            .withPropertyValues("pabal.security.jwt.internal-issuer.enabled=true");

    @Test
    void reuse_detection_commits_family_revocation_even_though_refresh_transaction_rolls_back() {
        contextRunner.run(context -> {
            TransactionalRefreshTokenStore store = context.getBean(TransactionalRefreshTokenStore.class);
            RecordingTransactionManager transactionManager = context.getBean(RecordingTransactionManager.class);
            UUID reusedTokenId = UUID.randomUUID();
            UUID replacementTokenId = UUID.randomUUID();
            store.seed(usedToken(reusedTokenId, hash(REUSED_RAW_TOKEN), replacementTokenId));
            store.seed(activeToken(replacementTokenId, hash("n".repeat(43))));

            assertThatThrownBy(() -> context.getBean(RefreshTokenService.class).refresh(REUSED_RAW_TOKEN))
                    .isInstanceOf(InvalidRefreshTokenException.class);

            assertThat(store.committed(replacementTokenId).revokedAt()).isEqualTo(NOW);
            assertThat(transactionManager.events).containsExactly(
                    "begin tx-1",
                    "rollback tx-1",
                    "begin tx-2",
                    "commit tx-2"
            );
        });
    }

    @Test
    void writes_in_refresh_transaction_are_discarded_when_reuse_detection_rolls_it_back() {
        contextRunner.run(context -> {
            TransactionalRefreshTokenStore store = context.getBean(TransactionalRefreshTokenStore.class);
            UUID currentTokenId = UUID.randomUUID();
            UUID concurrentReplacementId = UUID.randomUUID();
            String rawToken = "c".repeat(43);
            store.seed(activeToken(currentTokenId, hash(rawToken)));
            store.seed(activeToken(concurrentReplacementId, hash("x".repeat(43))));
            store.failNextMarkUsedAs(usedToken(currentTokenId, hash(rawToken), concurrentReplacementId));

            assertThatThrownBy(() -> context.getBean(RefreshTokenService.class).refresh(rawToken))
                    .isInstanceOf(InvalidRefreshTokenException.class);

            assertThat(store.committed(concurrentReplacementId).revokedAt()).isEqualTo(NOW);
            assertThat(store.committedIds()).containsExactlyInAnyOrder(currentTokenId, concurrentReplacementId);
        });
    }

    private static RefreshTokenRecord activeToken(UUID id, String tokenHash) {
        return new RefreshTokenRecord(
                id,
                tokenHash,
                TENANT_ID,
                USER_ID,
                "subject",
                JwtAuthorityClaims.of(List.of(), List.of(), List.of()),
                NOW.minus(Duration.ofHours(1)),
                null,
                NOW.plus(Duration.ofDays(7)),
                null,
                null
        );
    }

    private static RefreshTokenRecord usedToken(UUID id, String tokenHash, UUID replacedByTokenId) {
        Instant usedAt = NOW.minus(Duration.ofMinutes(10));
        return new RefreshTokenRecord(
                id,
                tokenHash,
                TENANT_ID,
                USER_ID,
                "subject",
                JwtAuthorityClaims.of(List.of(), List.of(), List.of()),
                NOW.minus(Duration.ofHours(1)),
                usedAt,
                NOW.plus(Duration.ofDays(7)),
                usedAt,
                replacedByTokenId
        );
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    @Configuration
    @EnableTransactionManagement
    @Import({RefreshTokenService.class, AccessTokenIssuer.class, RefreshTokenReplayPolicy.class})
    static class TransactionalRefreshTokenContext {

        @Bean
        RecordingTransactionManager transactionManager() {
            return new RecordingTransactionManager();
        }

        @Bean
        TransactionOperations transactionOperations(RecordingTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }

        @Bean
        TransactionalRefreshTokenStore refreshTokenStore() {
            return new TransactionalRefreshTokenStore();
        }

        @Bean
        RefreshTokenReplayCache refreshTokenReplayCache() {
            return new EmptyRefreshTokenReplayCache();
        }

        @Bean
        JwtSecurityProperties jwtSecurityProperties() {
            return new JwtSecurityProperties(
                    "https://issuer.example.test",
                    "pabal-api",
                    "uid",
                    "tenant_id",
                    "sub",
                    Duration.ofSeconds(30),
                    Duration.ofMinutes(60),
                    Duration.ofMinutes(90),
                    Duration.ofDays(7)
            );
        }

        @Bean
        RefreshTokenReplayProperties refreshTokenReplayProperties() {
            return new RefreshTokenReplayProperties(Duration.ofSeconds(3), Duration.ofSeconds(30));
        }

        @Bean
        JwtEncoder jwtEncoder() {
            OctetSequenceKey key = new OctetSequenceKey.Builder(
                    "transaction-test-internal-issuer-signing-material".getBytes(StandardCharsets.UTF_8)
            ).keyID("transaction-test").build();
            return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        }

        @Bean
        ClockPort clockPort() {
            return () -> NOW;
        }
    }

    static final class RecordingTransactionManager extends AbstractPlatformTransactionManager {

        private final List<String> events = new ArrayList<>();
        private int sequence;
        private String current;

        @Override
        protected Object doGetTransaction() {
            return new FakeTransaction(current);
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return ((FakeTransaction) transaction).existing != null;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            FakeTransaction fakeTransaction = (FakeTransaction) transaction;
            fakeTransaction.id = "tx-" + (++sequence);
            current = fakeTransaction.id;
            events.add("begin " + fakeTransaction.id);
        }

        @Override
        protected Object doSuspend(Object transaction) {
            String suspended = current;
            current = null;
            return suspended;
        }

        @Override
        protected void doResume(Object transaction, Object suspendedResources) {
            current = (String) suspendedResources;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            events.add("commit " + ((FakeTransaction) status.getTransaction()).id);
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            events.add("rollback " + ((FakeTransaction) status.getTransaction()).id);
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            current = null;
        }

        private static final class FakeTransaction {
            private final String existing;
            private String id;

            private FakeTransaction(String existing) {
                this.existing = existing;
            }
        }
    }

    static final class TransactionalRefreshTokenStore implements RefreshTokenStore {

        private final Map<UUID, RefreshTokenRecord> committed = new ConcurrentHashMap<>();
        private RefreshTokenRecord markUsedFailureState;

        void seed(RefreshTokenRecord token) {
            committed.put(token.id(), token);
        }

        void failNextMarkUsedAs(RefreshTokenRecord concurrentlyUsedState) {
            markUsedFailureState = concurrentlyUsedState;
        }

        RefreshTokenRecord committed(UUID tokenId) {
            return committed.get(tokenId);
        }

        List<UUID> committedIds() {
            return List.copyOf(committed.keySet());
        }

        @Override
        public void save(RefreshTokenRecord token) {
            write(state -> state.put(token.id(), token));
        }

        @Override
        public Optional<RefreshTokenRecord> findByTokenHash(String tokenHash) {
            return committed.values().stream()
                    .filter(token -> token.tokenHash().equals(tokenHash))
                    .findFirst();
        }

        @Override
        public boolean markUsedAndRevoke(UUID tokenId, UUID replacedByTokenId, Instant usedAt) {
            if (markUsedFailureState != null) {
                committed.put(markUsedFailureState.id(), markUsedFailureState);
                markUsedFailureState = null;
                return false;
            }
            RefreshTokenRecord token = committed.get(tokenId);
            write(state -> state.put(tokenId, withState(token, usedAt, usedAt, replacedByTokenId)));
            return true;
        }

        @Override
        public boolean revoke(UUID tokenId, UUID replacedByTokenId, Instant revokedAt) {
            write(state -> state.computeIfPresent(
                    tokenId,
                    (id, token) -> withState(token, token.usedAt(), revokedAt, replacedByTokenId)
            ));
            return true;
        }

        @Override
        public void revokeTokenFamily(UUID rootTokenId, Instant revokedAt) {
            write(state -> {
                UUID tokenId = rootTokenId;
                while (tokenId != null && state.containsKey(tokenId)) {
                    RefreshTokenRecord token = state.get(tokenId);
                    if (token.revokedAt() == null) {
                        state.put(tokenId, withState(token, token.usedAt(), revokedAt, token.replacedByTokenId()));
                    }
                    tokenId = token.replacedByTokenId();
                }
            });
        }

        @Override
        public void revokeUserTokens(UUID tenantId, UUID userId, Instant revokedAt) {
            throw new UnsupportedOperationException();
        }

        private void write(Consumer<Map<UUID, RefreshTokenRecord>> change) {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                change.accept(committed);
                return;
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    change.accept(committed);
                }
            });
        }

        private static RefreshTokenRecord withState(
                RefreshTokenRecord token,
                Instant usedAt,
                Instant revokedAt,
                UUID replacedByTokenId
        ) {
            return new RefreshTokenRecord(
                    token.id(),
                    token.tokenHash(),
                    token.tenantId(),
                    token.userId(),
                    token.subject(),
                    token.authorityClaims(),
                    token.issuedAt(),
                    usedAt,
                    token.expiresAt(),
                    revokedAt,
                    replacedByTokenId
            );
        }
    }

    private static final class EmptyRefreshTokenReplayCache implements RefreshTokenReplayCache {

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
