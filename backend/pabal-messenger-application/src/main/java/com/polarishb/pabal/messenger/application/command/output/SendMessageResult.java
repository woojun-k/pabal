package com.polarishb.pabal.messenger.application.command.output;

import java.time.Instant;
import java.util.UUID;

public record SendMessageResult(
    UUID chatRoomId,
    UUID messageId,
    long sequence,
    UUID clientMessageId,
    Instant createdAt,
    boolean isDuplicated
) {}
