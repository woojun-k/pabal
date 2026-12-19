package com.polarishb.pabal.messenger.infrastructure.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.MessageBuilder;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class SessionOrderedTaskExecutorTest {

    private final SessionOrderedTaskExecutor executor = new SessionOrderedTaskExecutor();
    private final ExecutorSubscribableChannel channel = new ExecutorSubscribableChannel(executor);

    @BeforeEach
    void start() {
        executor.setCorePoolSize(4);
        executor.initialize();
    }

    @AfterEach
    void stop() {
        executor.shutdown();
    }

    @Test
    void messages_of_a_session_are_handled_in_the_order_they_were_sent() throws Exception {
        int messageCount = 200;
        List<Object> handled = new CopyOnWriteArrayList<>();
        CountDownLatch done = new CountDownLatch(messageCount);
        subscribe(message -> {
            // 먼저 온 메시지를 더 오래 처리해, 나란히 처리하면 순서가 바뀌게 한다.
            if ((int) message.getPayload() % 2 == 0) {
                Thread.sleep(1);
            }
            handled.add(message.getPayload());
            done.countDown();
        });

        IntStream.range(0, messageCount).forEach(number -> send("session", number));

        assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(handled).containsExactlyElementsOf(IntStream.range(0, messageCount).boxed().toList());
    }

    @Test
    void busy_session_does_not_block_other_sessions() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch otherHandled = new CountDownLatch(1);
        subscribe(message -> {
            if ("busy".equals(SimpMessageHeaderAccessor.getSessionId(message.getHeaders()))) {
                release.await(10, TimeUnit.SECONDS);
            } else {
                otherHandled.countDown();
            }
        });

        try {
            IntStream.range(0, 10).forEach(number -> send("busy", number));
            send("other", 0);

            assertThat(otherHandled.await(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            release.countDown();
        }
    }

    @Test
    void failed_message_does_not_block_the_next_one() throws Exception {
        CountDownLatch nextHandled = new CountDownLatch(1);
        subscribe(message -> {
            if (message.getPayload().equals(0)) {
                throw new IllegalStateException("handler failed");
            }
            nextHandled.countDown();
        });

        send("session", 0);
        send("session", 1);

        assertThat(nextHandled.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private void subscribe(ThrowingHandler handler) {
        channel.subscribe((MessageHandler) message -> {
            try {
                handler.handle(message);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void send(String sessionId, int number) {
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
        headers.setSessionId(sessionId);
        channel.send(MessageBuilder.createMessage(number, headers.getMessageHeaders()));
    }

    private interface ThrowingHandler {
        void handle(Message<?> message) throws InterruptedException;
    }
}
