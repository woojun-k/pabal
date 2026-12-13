package com.polarishb.pabal.messenger.realtime;

import com.polarishb.pabal.security.token.JwtAuthorityClaims;
import com.polarishb.pabal.security.token.RefreshTokenService;
import com.polarishb.pabal.support.OtelCollectorTestConfiguration;
import com.polarishb.pabal.support.PostgresTestConfiguration;
import com.polarishb.pabal.support.RedisTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "PABAL_DATASOURCE_URL=provided-by-testcontainers",
                "PABAL_DATASOURCE_USERNAME=provided-by-testcontainers",
                "PABAL_DATASOURCE_PASSWORD=provided-by-testcontainers",
                "PABAL_REDIS_HOST=provided-by-testcontainers",
                "PABAL_REDIS_SSL_ENABLED=false",
                "PABAL_JWT_ISSUER_URI=https://issuer.test",
                "PABAL_JWT_INTERNAL_ISSUER_ENABLED=true",
                "PABAL_JWT_INTERNAL_ISSUER_SIGNING_MATERIAL=prod-profile-test-only-signing-material",
                "PABAL_STOMP_RELAY_HOST=unused",
                "PABAL_STOMP_CLIENT_LOGIN=unused",
                "PABAL_STOMP_CLIENT_PASSCODE=unused",
                "PABAL_STOMP_SYSTEM_LOGIN=unused",
                "PABAL_STOMP_SYSTEM_PASSCODE=unused",
                "PABAL_WEBSOCKET_ALLOWED_ORIGIN_PATTERNS=https://app.test",
                "pabal.websocket.relay.enabled=false"
        }
)
@ActiveProfiles("prod")
@Import({
        PostgresTestConfiguration.class,
        RedisTestConfiguration.class,
        OtelCollectorTestConfiguration.class
})
@DirtiesContext
class ProdProfileStompConnectIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Test
    void client_connects_with_a_bearer_token_only() throws Exception {
        StompSession session = connect(accessToken());

        assertThat(session.isConnected()).isTrue();
        session.disconnect();
    }

    @Test
    void connect_is_rejected_when_token_signature_is_invalid() {
        String token = accessToken();
        String forged = token.substring(0, token.lastIndexOf('.') + 1) + "A".repeat(43);

        assertThatThrownBy(() -> connect(forged)).isInstanceOf(ExecutionException.class);
    }

    private String accessToken() {
        UUID userId = UUID.randomUUID();
        return refreshTokenService.issueTokenPair(
                userId,
                UUID.randomUUID(),
                userId.toString(),
                JwtAuthorityClaims.empty()
        ).accessToken();
    }

    private StompSession connect(String accessToken) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        return new WebSocketStompClient(new StandardWebSocketClient()).connectAsync(
                "ws://localhost:" + port + "/websocket",
                new WebSocketHttpHeaders(),
                connectHeaders,
                new StompSessionHandlerAdapter() {
                }
        ).get(10, TimeUnit.SECONDS);
    }
}
