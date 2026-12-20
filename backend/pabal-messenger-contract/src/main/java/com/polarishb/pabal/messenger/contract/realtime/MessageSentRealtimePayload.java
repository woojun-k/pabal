package com.polarishb.pabal.messenger.contract.realtime;

import java.util.List;
import java.time.Instant;
import java.util.UUID;

public record MessageSentRealtimePayload(
    UUID messageId,
    UUID chatRoomId,
    long sequence,
    UUID senderId,
    UUID clientMessageId,
    UUID replyToMessageId,
    String content,
    List<File> files,
    Instant createdAt
) implements RoomEventPayload {

    /** 파일 데이터는 싣지 않는다. 받은 쪽이 {@code fileId}로 내려받는다. */
    public record File(UUID fileId, String name, String contentType, long size) {}
}
