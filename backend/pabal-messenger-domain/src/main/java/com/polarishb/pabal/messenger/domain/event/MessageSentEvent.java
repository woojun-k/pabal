package com.polarishb.pabal.messenger.domain.event;

import java.util.List;
import com.polarishb.pabal.common.event.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record MessageSentEvent(
    UUID tenantId,
    UUID messageId,
    UUID chatRoomId,
    UUID senderId,
    UUID clientMessageId,
    UUID replyToMessageId,
    long sequence,
    String content,
    List<File> files,
    Instant occurredAt,
    Long aggregateVersion
) implements DomainEvent {

    public record File(UUID id, String name, String contentType, long size) {}
}
