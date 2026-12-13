package com.polarishb.pabal.messenger.infrastructure.realtime.ws.destination;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record RoomTopic(UUID tenantId, UUID chatRoomId) {

    private static final Pattern PATTERN = Pattern.compile(
            "^/topic/tenants/([0-9a-fA-F\\-]+)/chat-rooms/([0-9a-fA-F\\-]+)/(events|typing)$"
    );

    public static Optional<RoomTopic> parse(String destination) {
        if (destination == null) {
            return Optional.empty();
        }
        Matcher matcher = PATTERN.matcher(destination);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new RoomTopic(UUID.fromString(matcher.group(1)), UUID.fromString(matcher.group(2))));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
