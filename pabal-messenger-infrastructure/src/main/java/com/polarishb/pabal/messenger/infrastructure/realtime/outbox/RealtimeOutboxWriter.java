package com.polarishb.pabal.messenger.infrastructure.realtime.outbox;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.util.Collection;

@Component
@RequiredArgsConstructor
public class RealtimeOutboxWriter {

    private final RealtimeOutbox outbox;
    private final RealtimeOutboxDispatcher dispatcher;
    private final JsonMapper jsonMapper;

    /**
     * 현재 transaction에 메시지를 저장한다. 커밋되면 전달을 시작한다.
     */
    public void write(Collection<String> destinations, Object payload) {
        if (destinations.isEmpty()) {
            return;
        }
        outbox.append(destinations, jsonMapper.writeValueAsString(payload));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dispatcher.wake();
            }
        });
    }
}
