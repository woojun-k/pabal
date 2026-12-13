package com.polarishb.pabal.messenger.api.query.http.response;

import java.time.Instant;
import java.util.UUID;

public record RoomResponse(
        UUID roomId,
        String name,
        String type,
        UUID directPartnerId,
        String status,
        UUID lastMessageId,
        long lastMessageSequence,
        Instant lastMessageAt,
        String lastMessagePreview,
        long unreadCount,
        boolean hasUnreadMention,
        Instant joinedAt
) {
}
