package com.polarishb.pabal.messenger.infrastructure.realtime.ws.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "pabal.websocket.room-access")
public record WebsocketRoomAccessProperties(
    @DefaultValue("5s") Duration recheckInterval
) {
}
