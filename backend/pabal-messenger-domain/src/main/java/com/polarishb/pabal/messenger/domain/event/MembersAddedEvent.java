package com.polarishb.pabal.messenger.domain.event;

import com.polarishb.pabal.common.event.DomainEvent;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** 방이 새로 생겼거나 나갔던 1:1 대화방에 돌아와 구독을 시작해야 한다. {@code userIds}에는 방을 만든 사용자도 들어 있다. */
public record MembersAddedEvent(
    UUID tenantId,
    UUID chatRoomId,
    List<UUID> userIds,
    Instant addedAt
) implements DomainEvent {}
