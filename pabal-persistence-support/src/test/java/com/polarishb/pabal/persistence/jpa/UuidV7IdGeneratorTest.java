package com.polarishb.pabal.persistence.jpa;

import com.polarishb.pabal.common.util.UuidV7;
import org.hibernate.generator.EventType;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class UuidV7IdGeneratorTest {

    private final UuidV7IdGenerator generator = new UuidV7IdGenerator(null, null, null);

    @Test
    void generates_increasing_v7_ids() {
        UUID first = generate(null);
        UUID second = generate(null);

        assertThat(UuidV7.isV7(first)).isTrue();
        assertThat(UuidV7.compare(first, second)).isNegative();
    }

    @Test
    void keeps_id_assigned_by_the_caller() {
        UUID assigned = UUID.randomUUID();

        assertThat(generate(assigned)).isEqualTo(assigned);
        assertThat(generator.allowAssignedIdentifiers()).isTrue();
    }

    private UUID generate(UUID currentValue) {
        return (UUID) generator.generate(null, null, currentValue, EventType.INSERT);
    }
}
