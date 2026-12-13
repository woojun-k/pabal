package com.polarishb.pabal.messenger.domain.event;

import com.polarishb.pabal.common.event.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record MessageReactionChangedEvent(
    UUID tenantId,
    UUID messageId,
    UUID chatRoomId,
    long sequence,
    UUID userId,
    String emoji,
    boolean reacted,
    Instant occurredAt,
    Long aggregateVersion
) implements DomainEvent {}
