package com.polarishb.pabal.messenger.contract.realtime;

import java.util.UUID;

public record MessageReactionChangedRealtimePayload(
    UUID messageId,
    UUID chatRoomId,
    long sequence,
    UUID userId,
    String emoji,
    boolean reacted
) implements RoomEventPayload {}
