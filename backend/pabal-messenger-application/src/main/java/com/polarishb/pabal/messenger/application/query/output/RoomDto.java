package com.polarishb.pabal.messenger.application.query.output;

import java.time.Instant;
import java.util.UUID;

public record RoomDto(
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
