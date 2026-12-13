package com.polarishb.pabal.persistence.jpa;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.util.Objects;
import java.util.UUID;

public final class OptimisticLocks {

    private OptimisticLocks() {
    }

    public static void requireVersion(Class<?> entityType, UUID id, Long actualVersion, Long expectedVersion) {
        if (!Objects.equals(actualVersion, expectedVersion)) {
            throw new ObjectOptimisticLockingFailureException(entityType, id);
        }
    }
}
