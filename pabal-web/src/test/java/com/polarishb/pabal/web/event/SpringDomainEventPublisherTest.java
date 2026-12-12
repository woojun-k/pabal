package com.polarishb.pabal.web.event;

import com.polarishb.pabal.common.event.DomainEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class SpringDomainEventPublisherTest {

    private final List<Object> delivered = new ArrayList<>();
    private final SpringDomainEventPublisher publisher = new SpringDomainEventPublisher(event -> {
        if (event instanceof UndeliverableEvent) {
            throw new IllegalStateException("broker unavailable");
        }
        delivered.add(event);
    });

    @BeforeEach
    void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    @AfterEach
    void endTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void delivery_failure_after_commit_neither_fails_the_caller_nor_drops_later_events() {
        DeliverableEvent later = new DeliverableEvent();
        publisher.publishAfterCommit(new UndeliverableEvent());
        publisher.publishAfterCommit(later);
        assertThat(delivered).isEmpty();

        assertThatCode(TransactionSynchronizationUtils::triggerAfterCommit).doesNotThrowAnyException();

        assertThat(delivered).containsExactly(later);
    }

    private record UndeliverableEvent() implements DomainEvent {
    }

    private record DeliverableEvent() implements DomainEvent {
    }
}
