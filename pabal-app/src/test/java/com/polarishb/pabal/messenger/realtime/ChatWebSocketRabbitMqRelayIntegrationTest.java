package com.polarishb.pabal.messenger.realtime;

import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.messaging.simp.stomp.StompBrokerRelayMessageHandler;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

import java.time.Duration;
import java.util.function.BooleanSupplier;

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

        await("session queues removed", () -> rabbitmqctl("list_queues", "name").isBlank());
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
        return rabbitmqctl("list_bindings", "source_name", "routing_key").lines()
                .filter(line -> line.startsWith("amq."))
                .map(line -> line.split("\t")[1])
                .reduce("", (keys, key) -> keys.isEmpty() ? key : keys + "\n" + key);
    }

    private static String rabbitmqctl(String command, String... columns) {
        try {
            String[] arguments = new String[columns.length + 4];
            arguments[0] = "rabbitmqctl";
            arguments[1] = "--quiet";
            arguments[2] = "--no-table-headers";
            arguments[3] = command;
            System.arraycopy(columns, 0, arguments, 4, columns.length);
            var result = RABBITMQ.execInContainer(arguments);
            assertThat(result.getExitCode()).as(result.getStderr()).isZero();
            return result.getStdout();
        } catch (Exception ex) {
            throw new IllegalStateException("rabbitmqctl failed", ex);
        }
    }

    private static void await(String description, BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(15).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as(description).isLessThan(deadline);
            Thread.onSpinWait();
        }
    }
}
