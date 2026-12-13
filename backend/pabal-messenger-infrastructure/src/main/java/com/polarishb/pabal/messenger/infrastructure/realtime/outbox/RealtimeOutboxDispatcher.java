package com.polarishb.pabal.messenger.infrastructure.realtime.outbox;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.broker.BrokerAvailabilityEvent;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.MimeTypeUtils;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * outbox에 쌓인 메시지를 저장된 순서대로 broker에 보내고, 보낸 것만 지운다.
 *
 * <p>보낸 뒤 지우기 전에 중단되면 다시 보낸다. payload가 저장된 값 그대로이므로 client는 {@code eventId}로 중복을 거른다.
 */
@Slf4j
@Component
public class RealtimeOutboxDispatcher {

    private static final int BATCH_SIZE = 100;
    private static final Duration SHUTDOWN_TIMEOUT = Duration.ofSeconds(5);

    private final RealtimeOutbox outbox;
    private final SimpMessagingTemplate messagingTemplate;
    private final TransactionOperations transactions;
    private final long pollIntervalMs;

    private final Semaphore pending = new Semaphore(0);
    private final Thread worker = Thread.ofPlatform().name("realtime-outbox").daemon().unstarted(this::run);
    private volatile boolean brokerAvailable;
    private volatile boolean closed;

    RealtimeOutboxDispatcher(
            RealtimeOutbox outbox,
            SimpMessagingTemplate messagingTemplate,
            TransactionOperations transactions,
            @Value("${pabal.messenger.realtime-outbox.poll-interval-ms:1000}") long pollIntervalMs
    ) {
        this.outbox = outbox;
        this.messagingTemplate = messagingTemplate;
        this.transactions = transactions;
        this.pollIntervalMs = pollIntervalMs;
    }

    /** 새 메시지가 커밋됐음을 알린다. 놓친 알림과 실패한 전달은 주기적으로 다시 확인한다. */
    public void wake() {
        pending.release();
    }

    @EventListener
    public synchronized void onBrokerAvailability(BrokerAvailabilityEvent event) {
        brokerAvailable = event.isBrokerAvailable();
        if (brokerAvailable && !closed && worker.getState() == Thread.State.NEW) {
            worker.start();
        }
        wake();
    }

    @EventListener(ContextClosedEvent.class)
    public synchronized void onContextClosed() throws InterruptedException {
        closed = true;
        wake();
        if (worker.isAlive()) {
            worker.join(SHUTDOWN_TIMEOUT);
        }
    }

    private void run() {
        boolean failing = false;
        while (!closed) {
            try {
                while (!closed && brokerAvailable && deliverBatch()) {
                    // 남은 메시지가 있으면 기다리지 않고 이어서 보낸다.
                }
                failing = false;
            } catch (RuntimeException ex) {
                if (!failing) {
                    log.error("Failed to deliver realtime outbox. Retrying every {} ms", pollIntervalMs, ex);
                }
                failing = true;
            }
            awaitPending();
        }
    }

    private void awaitPending() {
        try {
            pending.tryAcquire(pollIntervalMs, TimeUnit.MILLISECONDS);
            pending.drainPermits();
        } catch (InterruptedException ex) {
            closed = true;
        }
    }

    /**
     * @return 이어서 보낼 메시지가 더 있을 수 있으면 {@code true}
     */
    private boolean deliverBatch() {
        Batch batch = transactions.execute(status -> {
            List<RealtimeOutbox.Entry> entries = outbox.lockOldest(BATCH_SIZE);
            List<Long> delivered = new ArrayList<>(entries.size());
            RuntimeException failure = null;
            for (RealtimeOutbox.Entry entry : entries) {
                // batch를 시작한 뒤 연결이 끊겼을 수 있으므로 보내기 직전에 다시 확인한다.
                if (!brokerAvailable) {
                    break;
                }
                try {
                    send(entry);
                } catch (RuntimeException ex) {
                    failure = ex;
                    break;
                }
                delivered.add(entry.id());
            }
            if (!delivered.isEmpty()) {
                outbox.delete(delivered);
            }
            return new Batch(entries.size() == BATCH_SIZE, failure);
        });
        if (batch.failure() != null) {
            throw batch.failure();
        }
        return batch.full();
    }

    private void send(RealtimeOutbox.Entry entry) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
        messagingTemplate.send(
                entry.destination(),
                MessageBuilder.createMessage(entry.payload().getBytes(StandardCharsets.UTF_8), headers.getMessageHeaders())
        );
    }

    private record Batch(boolean full, RuntimeException failure) {
    }
}
