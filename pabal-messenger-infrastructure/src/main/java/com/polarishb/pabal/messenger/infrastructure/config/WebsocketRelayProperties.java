package com.polarishb.pabal.messenger.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "pabal.websocket.relay")
public record WebsocketRelayProperties(
    boolean enabled,
    String host,
    int port,
    String clientLogin,
    String clientPasscode,
    String systemLogin,
    String systemPasscode,
    String virtualHost,
    long systemHeartbeatSendInterval,
    long systemHeartbeatReceiveInterval,
    @DefaultValue Ssl ssl
) {

    public record Ssl(
        @DefaultValue("true") boolean enabled,
        String bundle
    ) {
    }
}
