package com.polarishb.pabal.tenant.application.service;

import com.polarishb.pabal.tenant.application.port.out.persistence.TenantRegistrationAccessRepository;
import com.polarishb.pabal.tenant.application.port.out.time.ClockPort;
import com.polarishb.pabal.tenant.application.port.out.token.TenantVerificationTokenGeneratorPort;
import com.polarishb.pabal.tenant.domain.exception.TenantRegistrationAccessDeniedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantRegistrationAccessServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-19T00:00:00Z");
    private static final String TOKEN = "abcdefghijklmnopqrstuvwxyzABCDEF0123456789_-";

    private final InMemoryAccessRepository accessRepository = new InMemoryAccessRepository();
    private final TenantVerificationTokenGeneratorPort tokenGeneratorPort = () -> TOKEN;
    private final ClockPort clockPort = () -> NOW;
    private final TenantRegistrationAccessService service =
            new TenantRegistrationAccessService(accessRepository, tokenGeneratorPort, clockPort);

    @Test
    void issue_returns_raw_token_and_stores_only_its_sha256_hash() {
        UUID registrationId = UUID.randomUUID();

        String issued = service.issue(registrationId);

        assertThat(issued).isEqualTo(TOKEN);
        String stored = accessRepository.hashes.get(registrationId);
        assertThat(stored).matches("^[0-9a-f]{64}$").isNotEqualTo(TOKEN);
        assertThat(accessRepository.createdAt.get(registrationId)).isEqualTo(NOW);
    }

    @Test
    void requireAccess_grants_the_issued_token() {
        UUID registrationId = UUID.randomUUID();
        String issued = service.issue(registrationId);

        assertThatCode(() -> service.requireAccess(registrationId, issued)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "wrong-token"})
    void requireAccess_denies_missing_blank_or_wrong_token(String presented) {
        UUID registrationId = UUID.randomUUID();
        service.issue(registrationId);

        assertThatThrownBy(() -> service.requireAccess(registrationId, presented))
                .isInstanceOf(TenantRegistrationAccessDeniedException.class);
    }

    @Test
    void requireAccess_denies_unknown_registration_with_the_same_exception() {
        assertThatThrownBy(() -> service.requireAccess(UUID.randomUUID(), TOKEN))
                .isInstanceOf(TenantRegistrationAccessDeniedException.class);
    }

    @Test
    void requireAccess_denies_a_token_issued_for_another_registration() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        service.issue(first);
        accessRepository.save(second, "0".repeat(64), NOW);

        assertThatThrownBy(() -> service.requireAccess(second, TOKEN))
                .isInstanceOf(TenantRegistrationAccessDeniedException.class);
    }

    private static final class InMemoryAccessRepository implements TenantRegistrationAccessRepository {

        private final Map<UUID, String> hashes = new HashMap<>();
        private final Map<UUID, Instant> createdAt = new HashMap<>();

        @Override
        public void save(UUID registrationId, String managementTokenHash, Instant createdAt) {
            hashes.put(registrationId, managementTokenHash);
            this.createdAt.put(registrationId, createdAt);
        }

        @Override
        public Optional<String> findManagementTokenHash(UUID registrationId) {
            return Optional.ofNullable(hashes.get(registrationId));
        }
    }
}
