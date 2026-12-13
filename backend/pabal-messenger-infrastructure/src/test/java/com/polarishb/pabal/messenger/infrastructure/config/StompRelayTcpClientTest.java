package com.polarishb.pabal.messenger.infrastructure.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ssl.DefaultSslBundleRegistry;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslStoreBundle;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.tcp.TcpConnection;
import org.springframework.messaging.tcp.TcpConnectionHandler;
import org.springframework.messaging.tcp.TcpOperations;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertPathBuilderException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StompRelayTcpClientTest {

    private static final char[] PASSWORD = "changeit".toCharArray();

    @TempDir
    static Path directory;

    private static KeyStore localhostStore;
    private static KeyStore otherHostStore;

    private TcpOperations<byte[]> client;

    @BeforeAll
    static void createCertificates() throws Exception {
        localhostStore = selfSigned("localhost");
        otherHostStore = selfSigned("other.example.com");
    }

    @AfterEach
    void shutdown() {
        if (client != null) {
            client.shutdownAsync().join();
        }
    }

    @Test
    void sends_stomp_connect_over_tls_to_trusted_broker() throws Exception {
        try (SSLServerSocket broker = startBroker(localhostStore)) {
            CompletableFuture<String> received = receiveFrame(broker);

            connect(broker, localhostStore).get(10, TimeUnit.SECONDS);

            assertThat(received.get(10, TimeUnit.SECONDS)).startsWith("CONNECT\n").contains("passcode:secret");
        }
    }

    @Test
    void rejects_broker_with_untrusted_certificate() throws Exception {
        try (SSLServerSocket broker = startBroker(localhostStore)) {
            receiveFrame(broker);

            assertThatThrownBy(() -> connect(broker, otherHostStore).get(10, TimeUnit.SECONDS))
                    .hasRootCauseInstanceOf(CertPathBuilderException.class);
        }
    }

    @Test
    void rejects_trusted_certificate_issued_for_another_host() throws Exception {
        try (SSLServerSocket broker = startBroker(otherHostStore)) {
            receiveFrame(broker);

            assertThatThrownBy(() -> connect(broker, otherHostStore).get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(SSLHandshakeException.class)
                    .hasMessageContaining("localhost");
        }
    }

    private CompletableFuture<Void> connect(SSLServerSocket broker, KeyStore trustStore) {
        var bundles = new DefaultSslBundleRegistry("relay", SslBundle.of(SslStoreBundle.of(null, null, trustStore)));
        client = StompRelayTcpClient.create(relay(broker.getLocalPort()), bundles);

        CompletableFuture<Void> outcome = new CompletableFuture<>();
        client.connectAsync(new TcpConnectionHandler<>() {
            @Override
            public void afterConnected(TcpConnection<byte[]> connection) {
                StompHeaderAccessor headers = StompHeaderAccessor.create(StompCommand.CONNECT);
                headers.setPasscode("secret");
                connection.sendAsync(MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders()))
                        .whenComplete((ignored, failure) -> complete(failure));
            }

            @Override
            public void afterConnectFailure(Throwable failure) {
                complete(failure);
            }

            @Override
            public void handleMessage(Message<byte[]> message) {
            }

            @Override
            public void handleFailure(Throwable failure) {
                complete(failure);
            }

            @Override
            public void afterConnectionClosed() {
            }

            private void complete(Throwable failure) {
                if (failure == null) {
                    outcome.complete(null);
                } else {
                    outcome.completeExceptionally(failure);
                }
            }
        });
        return outcome;
    }

    private WebsocketRelayProperties relay(int port) {
        return new WebsocketRelayProperties(
                true, "localhost", port, "guest", "secret", "guest", "secret", "/", 0, 0,
                new WebsocketRelayProperties.Ssl(true, "relay")
        );
    }

    private static SSLServerSocket startBroker(KeyStore keyStore) throws Exception {
        KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keyManagers.init(keyStore, PASSWORD);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keyManagers.getKeyManagers(), null, null);
        return (SSLServerSocket) context.getServerSocketFactory().createServerSocket(0);
    }

    private static CompletableFuture<String> receiveFrame(SSLServerSocket broker) {
        return CompletableFuture.supplyAsync(() -> {
            try (SSLSocket socket = (SSLSocket) broker.accept(); InputStream input = socket.getInputStream()) {
                StringBuilder frame = new StringBuilder();
                for (int next = input.read(); next > 0; next = input.read()) {
                    frame.append((char) next);
                }
                return frame.toString();
            } catch (IOException ex) {
                return "";
            }
        });
    }

    private static KeyStore selfSigned(String host) throws Exception {
        Path file = directory.resolve(host + ".p12");
        Process keytool = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "broker", "-keyalg", "EC", "-groupname", "secp256r1",
                "-dname", "CN=" + host, "-ext", "san=dns:" + host,
                "-storetype", "PKCS12", "-keystore", file.toString(), "-storepass", new String(PASSWORD)
        ).redirectErrorStream(true).start();
        String output = new String(keytool.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(keytool.waitFor()).as(output).isZero();

        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(file)) {
            keyStore.load(input, PASSWORD);
        }
        return keyStore;
    }
}
