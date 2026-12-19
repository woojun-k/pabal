package com.polarishb.pabal.messenger.api.query.http.response;

import java.time.Instant;
import java.util.UUID;

public record FoundMessageResponse(
        UUID messageId,
        UUID chatRoomId,
        UUID senderId,
        long sequence,
        String preview,
        Instant createdAt
) {
}
