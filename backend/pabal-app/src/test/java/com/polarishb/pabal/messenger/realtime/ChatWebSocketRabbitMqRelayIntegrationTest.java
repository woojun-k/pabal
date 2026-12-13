package com.polarishb.pabal.messenger.realtime;

import com.polarishb.pabal.messenger.infrastructure.realtime.outbox.RealtimeOutboxWriter;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.stomp.StompBrokerRelayMessageHandler;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionOperations;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@PabalSpringBootIntegrationTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "pabal.websocket.room-access.recheck-interval=200ms"
)
@DirtiesContext
class ChatWebSocketRabbitMqRelayIntegrationTest extends ChatWebSocketMvpIntegrationTest {

    private static final int STOMP_PORT = 61613;
    private static final GenericContainer<?> RABBITMQ = new GenericContainer<>("rabbitmq:4.4")
            .withCopyToContainer(Transferable.of("[rabbitmq_stomp]."), "/etc/rabbitmq/enabled_plugins")
            .withCopyToContainer(Transferable.of("loopback_users = none\n"), "/etc/rabbitmq/conf.d/90-test.conf")
            .withExposedPorts(STOMP_PORT)
            .waitingFor(Wait.forLogMessage(".*startup complete.*", 1));

    @Autowired
    private StompBrokerRelayMessageHandler relay;
    @Autowired
    private RealtimeOutboxWriter outboxWriter;
    @Autowired
    private TransactionOperations transactions;
    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void relayProperties(DynamicPropertyRegistry registry) {
        RABBITMQ.start();
        registry.add("pabal.websocket.relay.enabled", () -> true);
        registry.add("pabal.websocket.relay.host", RABBITMQ::getHost);
        registry.add("pabal.websocket.relay.port", () -> RABBITMQ.getMappedPort(STOMP_PORT));
        registry.add("pabal.websocket.relay.ssl.enabled", () -> false);
    }

    @AfterAll
    static void stopBroker() {
        RABBITMQ.stop();
    }

    @BeforeEach
    void awaitBroker() throws Exception {
        await("relay connected to broker", relay::isBrokerAvailable);
        await("previous sessions released", () -> brokerBindings().isEmpty());
    }

    @Test
    void finished_session_leaves_no_queue_on_broker() throws Exception {
        leaving_member_receives_subscription_revocation_on_user_control_queue();

        // 남는 하나는 애플리케이션이 다른 instance의 사용자 알림을 받는 queue다.
        await("session queues removed", () -> listRows("list_queues", "name").lines().count() == 1);
    }

    @Test
    void events_written_while_broker_is_down_are_delivered_after_it_recovers() {
        UUID tenantId = UUID.randomUUID();
        String destination = "/topic/tenants/" + tenantId + "/chat-rooms/" + UUID.randomUUID() + "/events";
        rabbitmqctl("stop_app");
        try {
            await("relay disconnected", () -> !relay.isBrokerAvailable());
            transactions.executeWithoutResult(status -> outboxWriter.write(List.of(destination), Map.of("type", "TEST")));
            assertThat(undelivered(destination)).isEqualTo(1);
        } finally {
            rabbitmqctl("start_app");
        }

        await("event delivered after recovery", () -> undelivered(destination) == 0);
    }

    private int undelivered(String destination) {
        return jdbc.queryForObject("select count(*) from realtime_outbox where destination = ?", Integer.class, destination);
    }

    @Override
    void awaitSubscriptionCount(String destination, int expectedCount) {
        super.awaitSubscriptionCount(destination, expectedCount);
        String routingKey = destination
                .replaceFirst("^/user/queue/", "")
                .replaceFirst("^/topic/", "")
                .replace('/', '.');
        await(
                "broker subscriptions for " + routingKey,
                () -> brokerBindings().lines().filter(key -> key.startsWith(routingKey)).count() >= expectedCount
        );
    }

    private static String brokerBindings() {
        return listRows("list_bindings", "source_name", "routing_key").lines()
                .filter(line -> line.startsWith("amq."))
                .map(line -> line.split("\t")[1])
                .filter(key -> !key.equals("unresolved-user-destination"))
                .reduce("", (keys, key) -> keys.isEmpty() ? key : keys + "\n" + key);
    }

    private static String listRows(String command, String... columns) {
        return rabbitmqctl(Stream.concat(
                Stream.of("--quiet", "--no-table-headers", command),
                Stream.of(columns)
        ).toArray(String[]::new));
    }

    private static String rabbitmqctl(String... arguments) {
        try {
            var result = RABBITMQ.execInContainer(
                    Stream.concat(Stream.of("rabbitmqctl"), Stream.of(arguments)).toArray(String[]::new)
            );
            assertThat(result.getExitCode()).as(result.getStderr()).isZero();
            return result.getStdout();
        } catch (Exception ex) {
            throw new IllegalStateException("rabbitmqctl failed", ex);
        }
    }

    private static void await(String description, BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as(description).isLessThan(deadline);
            Thread.onSpinWait();
        }
    }
}
