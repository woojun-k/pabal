package com.polarishb.pabal.messenger.infrastructure.realtime.outbox;

import com.polarishb.pabal.support.AbstractPostgresDataJpaTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.broker.BrokerAvailabilityEvent;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@Import(RealtimeOutbox.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class RealtimeOutboxDispatcherTest extends AbstractPostgresDataJpaTest {

    private final List<String> sent = new CopyOnWriteArrayList<>();
    private volatile String rejectedPayload;
    private volatile Runnable beforeBatch = () -> {};

    @Autowired
    private RealtimeOutbox outbox;
    @Autowired
    private JdbcClient jdbc;
    @Autowired
    private PlatformTransactionManager transactionManager;
    private RealtimeOutboxDispatcher dispatcher;

    @BeforeEach
    void createDispatcher() {
        MessageChannel broker = new MessageChannel() {
            @Override
            public boolean send(Message<?> message, long timeout) {
                String payload = new String((byte[]) message.getPayload(), StandardCharsets.UTF_8);
                if (payload.equals(rejectedPayload)) {
                    throw new MessageDeliveryException("broker unavailable");
                }
                sent.add(SimpMessageHeaderAccessor.getDestination(message.getHeaders()) + " " + payload);
                return true;
            }
        };
        dispatcher = new RealtimeOutboxDispatcher(
                outbox,
                new SimpMessagingTemplate(broker),
                new TransactionOperations() {
                    @Override
                    public <T> T execute(TransactionCallback<T> action) {
                        beforeBatch.run();
                        return new TransactionTemplate(transactionManager).execute(action);
                    }
                },
                20
        );
    }

    @AfterEach
    void stopDispatcher() throws InterruptedException {
        dispatcher.onContextClosed();
        jdbc.sql("DELETE FROM realtime_outbox").update();
    }

    @Test
    void failed_message_is_retried_without_losing_or_reordering_the_rest() {
        rejectedPayload = "2";
        append("/topic/a", "1", "2", "3");
        dispatcher.onBrokerAvailability(new BrokerAvailabilityEvent(true, this));

        await(() -> remaining() == 2);
        assertThat(sent).containsExactly("/topic/a 1");

        rejectedPayload = null;

        await(() -> remaining() == 0);
        assertThat(sent).containsExactly("/topic/a 1", "/topic/a 2", "/topic/a 3");
    }

    @Test
    void messages_wait_until_broker_becomes_available() throws InterruptedException {
        CountDownLatch batchStarted = new CountDownLatch(1);
        CountDownLatch brokerLost = new CountDownLatch(1);
        beforeBatch = () -> {
            batchStarted.countDown();
            awaitLatch(brokerLost);
        };
        dispatcher.onBrokerAvailability(new BrokerAvailabilityEvent(true, this));
        assertThat(batchStarted.await(10, TimeUnit.SECONDS)).isTrue();

        dispatcher.onBrokerAvailability(new BrokerAvailabilityEvent(false, this));
        append("/topic/a", "1");
        brokerLost.countDown();
        Thread.sleep(Duration.ofMillis(200));
        assertThat(sent).isEmpty();

        dispatcher.onBrokerAvailability(new BrokerAvailabilityEvent(true, this));

        await(() -> remaining() == 0);
        assertThat(sent).containsExactly("/topic/a 1");
    }

    @Test
    void backlog_larger_than_a_batch_is_delivered_in_order() {
        String[] payloads = IntStream.range(0, 250).mapToObj(String::valueOf).toArray(String[]::new);
        append("/topic/a", payloads);

        dispatcher.onBrokerAvailability(new BrokerAvailabilityEvent(true, this));

        await(() -> remaining() == 0);
        assertThat(sent).containsExactlyElementsOf(
                IntStream.range(0, 250).mapToObj(number -> "/topic/a " + number).toList()
        );
    }

    @Test
    void rolled_back_transaction_leaves_nothing_to_deliver() {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            outbox.append(List.of("/topic/a"), "1");
            status.setRollbackOnly();
        });

        assertThat(remaining()).isZero();
    }

    private void append(String destination, String... payloads) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (String payload : payloads) {
                outbox.append(List.of(destination), payload);
            }
        });
    }

    private long remaining() {
        return jdbc.sql("SELECT count(*) FROM realtime_outbox").query(Long.class).single();
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void await(BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("condition met before timeout").isLessThan(deadline);
            Thread.onSpinWait();
        }
    }
}
