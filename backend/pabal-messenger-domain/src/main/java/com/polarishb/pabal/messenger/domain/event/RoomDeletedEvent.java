package com.polarishb.pabal.messenger.domain.event;

import com.polarishb.pabal.common.event.DomainEvent;

import java.time.Instant;
import java.util.UUID;

public record RoomDeletedEvent(
    UUID tenantId,
    UUID chatRoomId,
    long sequence,
    Instant deletedAt,
    Long aggregateVersion
) implements DomainEvent {}
