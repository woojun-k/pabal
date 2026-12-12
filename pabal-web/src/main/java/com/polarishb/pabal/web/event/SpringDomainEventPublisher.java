package com.polarishb.pabal.web.event;

import com.polarishb.pabal.common.event.DomainEvent;
import com.polarishb.pabal.common.event.DomainEventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Component
@RequiredArgsConstructor
public class SpringDomainEventPublisher implements DomainEventPublisher {

    private final ApplicationEventPublisher delegate;

    @Override
    public void publishNow(DomainEvent event) {
        log.debug("Publishing event now: {}", event.getClass().getSimpleName());
        delegate.publishEvent(event);
    }

    /**
     * 데이터는 이미 커밋됐다. 여기서 예외를 던지면 호출자가 성공한 요청을 실패로 보고 재시도하므로 기록만 남긴다.
     */
    private void publishCommitted(DomainEvent event) {
        try {
            delegate.publishEvent(event);
        } catch (RuntimeException ex) {
            log.error("Failed to deliver committed event: {}", event.getClass().getSimpleName(), ex);
        }
    }

    @Override
    public void publishAfterCommit(DomainEvent event) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()
                || !TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Actual active transaction required for publishAfterCommit");
        }

        log.debug("Registering event for after-commit: {}", event.getClass().getSimpleName());

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        log.debug("Publishing event after commit: {}", event.getClass().getSimpleName());
                        publishCommitted(event);
                    }
                }
        );
    }
}
