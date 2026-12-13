package com.polarishb.pabal.messenger.contract.realtime;

import java.time.Instant;
import java.util.UUID;

public record RoomDeletedRealtimePayload(
    UUID chatRoomId,
    long sequence,
    Instant deletedAt
) implements RoomEventPayload {
}
