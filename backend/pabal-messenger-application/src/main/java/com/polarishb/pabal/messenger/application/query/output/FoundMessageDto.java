package com.polarishb.pabal.messenger.application.query.output;

import java.time.Instant;
import java.util.UUID;

/**
 * @param preview 검색어 앞뒤의 본문. 멘션은 이름으로 바꾼다.
 */
public record FoundMessageDto(
        UUID messageId,
        UUID chatRoomId,
        UUID senderId,
        long sequence,
        String preview,
        Instant createdAt
) {
}
