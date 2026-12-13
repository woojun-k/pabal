package com.polarishb.pabal.user.contract.persistence;

import com.polarishb.pabal.common.exception.InvalidInputException;
import com.polarishb.pabal.user.domain.model.User;
import com.polarishb.pabal.user.domain.model.type.UserStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PersistedUserTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID TENANT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final Instant CREATED_AT = Instant.parse("2026-07-02T01:00:00Z");
    private static final Instant UPDATED_AT = Instant.parse("2026-07-03T01:00:00Z");

    @Test
    void stored_row_survives_round_trip_through_domain() {
        UserState stored = state(ID, TENANT_ID, "Alice");

        PersistedUser persisted = UserPersistenceMapper.toPersisted(stored);

        assertThat(persisted.state()).isEqualTo(stored);
        assertThat(persisted.user().isActive()).isFalse();
        assertThat(UserPersistenceMapper.toState(persisted.user(), 7L)).isEqualTo(stored);
    }

    @Test
    void row_that_violates_domain_rules_is_rejected() {
        assertThatThrownBy(() -> UserPersistenceMapper.toPersisted(state(ID, TENANT_ID, " ")))
                .isInstanceOf(InvalidInputException.class);
    }

    @Test
    void user_cannot_be_paired_with_row_of_another_user_or_tenant() {
        User user = UserPersistenceMapper.toDomain(state(ID, TENANT_ID, "Alice"));

        assertThatThrownBy(() -> new PersistedUser(user, state(UUID.randomUUID(), TENANT_ID, "Alice")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PersistedUser(user, state(ID, UUID.randomUUID(), "Alice")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static UserState state(UUID id, UUID tenantId, String name) {
        return new UserState(id, tenantId, name, null, UserStatus.DISABLED, CREATED_AT, UPDATED_AT, 7L);
    }
}
