package com.polarishb.pabal.messenger.contract.realtime;

import java.time.Instant;
import java.util.UUID;

public record TypingEventPayload(
    UUID userId,
    String status,
    Instant occurredAt
) {
}
