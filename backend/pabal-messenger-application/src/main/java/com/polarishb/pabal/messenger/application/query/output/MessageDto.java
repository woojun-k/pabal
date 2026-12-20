package com.polarishb.pabal.messenger.application.query.output;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MessageDto(
        UUID messageId,
        UUID chatRoomId,
        UUID senderId,
        UUID clientMessageId,
        Long sequence,
        String content,
        String status,
        UUID replyToMessageId,
        Instant createdAt,
        Instant updatedAt,
        Instant deletedAt,
        List<MessageReactionDto> reactions,
        List<MessageFileDto> files
) {
    private static final String DELETED_STATUS = "DELETED";
    private static final String DELETED_TOMBSTONE_VALUE = "[deleted]";

    public String content() {
        if (DELETED_STATUS.equals(status)) {
            return DELETED_TOMBSTONE_VALUE;
        }
        return content;
    }

    public List<MessageReactionDto> reactions() {
        return DELETED_STATUS.equals(status) ? List.of() : reactions;
    }

    public List<MessageFileDto> files() {
        return DELETED_STATUS.equals(status) ? List.of() : files;
    }
}
