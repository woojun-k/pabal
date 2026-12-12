package com.polarishb.pabal.messenger.infrastructure.config;

import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.boot.ssl.SslOptions;
import org.springframework.messaging.simp.stomp.StompReactorNettyCodec;
import org.springframework.messaging.tcp.TcpOperations;
import org.springframework.messaging.tcp.reactor.ReactorNettyTcpClient;
import org.springframework.util.StringUtils;
import reactor.netty.tcp.TcpClient;

import javax.net.ssl.SSLException;

final class StompRelayTcpClient {

    private StompRelayTcpClient() {
    }

    static TcpOperations<byte[]> create(WebsocketRelayProperties relay, SslBundles sslBundles) {
        TcpClient client = TcpClient.create().host(relay.host()).port(relay.port());
        if (relay.ssl().enabled()) {
            SslContext sslContext = sslContext(relay.ssl().bundle(), sslBundles);
            client = client.secure(spec -> spec.sslContext(sslContext));
        }
        return new ReactorNettyTcpClient<>(client, new StompReactorNettyCodec());
    }

    private static SslContext sslContext(String bundleName, SslBundles sslBundles) {
        SslContextBuilder builder = SslContextBuilder.forClient().endpointIdentificationAlgorithm("HTTPS");
        if (StringUtils.hasText(bundleName)) {
            SslBundle bundle = sslBundles.getBundle(bundleName);
            SslOptions options = bundle.getOptions();
            builder.keyManager(bundle.getManagers().getKeyManagerFactory())
                    .trustManager(bundle.getManagers().getTrustManagerFactory())
                    .ciphers(SslOptions.asSet(options.getCiphers()))
                    .protocols(options.getEnabledProtocols());
        }
        try {
            return builder.build();
        } catch (SSLException ex) {
            throw new IllegalStateException("Failed to create TLS context for the STOMP relay", ex);
        }
    }
}
