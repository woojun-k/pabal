package com.polarishb.pabal.persistence.jpa;

import org.junit.jupiter.api.Test;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OptimisticLocksTest {

    private static final UUID ID = UUID.randomUUID();

    @Test
    void accepts_only_the_version_that_was_read() {
        // 128 이상은 Long cache 밖이라 참조로 비교하면 같은 값도 다르다고 판단한다.
        assertThatCode(() -> OptimisticLocks.requireVersion(Object.class, ID, Long.valueOf(1_000), Long.valueOf(1_000)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> OptimisticLocks.requireVersion(Object.class, ID, 2L, 1L))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void rejects_update_based_on_unsaved_state() {
        assertThatThrownBy(() -> OptimisticLocks.requireVersion(Object.class, ID, 0L, null))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
