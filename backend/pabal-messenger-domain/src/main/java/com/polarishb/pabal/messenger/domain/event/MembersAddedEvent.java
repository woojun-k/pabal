package com.polarishb.pabal.messenger.domain.event;

import com.polarishb.pabal.common.event.DomainEvent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 새로 만든 방에 멤버가 추가됐다. {@code userIds}에는 방을 만든 사용자도 들어 있다. */
public record MembersAddedEvent(
    UUID tenantId,
    UUID chatRoomId,
    List<UUID> userIds,
    Instant addedAt
) implements DomainEvent {}
