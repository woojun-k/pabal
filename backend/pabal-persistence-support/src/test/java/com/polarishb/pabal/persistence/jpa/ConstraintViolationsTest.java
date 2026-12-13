package com.polarishb.pabal.persistence.jpa;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class ConstraintViolationsTest {

    @Test
    void finds_constraint_name_reported_by_hibernate_in_nested_cause() {
        RuntimeException failure = new RuntimeException(
                "could not execute statement",
                new ConstraintViolationException("rejected", new SQLException("rejected"), "uq_message_client_id")
        );

        assertThat(ConstraintViolations.isCausedBy(failure, "uq_message_client_id")).isTrue();
        assertThat(ConstraintViolations.isCausedBy(failure, "uq_message_room_sequence")).isFalse();
    }

    @Test
    void falls_back_to_driver_message_when_constraint_name_is_not_reported() {
        RuntimeException failure = new RuntimeException(new SQLException(
                "ERROR: duplicate key value violates unique constraint \"uq_message_client_id\""
        ));

        assertThat(ConstraintViolations.isCausedBy(failure, "uq_message_client_id")).isTrue();
        assertThat(ConstraintViolations.isCausedBy(failure, "uq_message_room_sequence")).isFalse();
    }

    @Test
    void ignores_failures_without_message_or_constraint() {
        assertThat(ConstraintViolations.isCausedBy(new RuntimeException((String) null), "uq_message_client_id")).isFalse();
    }
}
