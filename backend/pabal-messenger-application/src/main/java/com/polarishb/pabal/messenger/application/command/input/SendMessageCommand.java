package com.polarishb.pabal.messenger.application.command.input;

import java.util.List;
import com.polarishb.pabal.messenger.application.command.SendableCommand;

import java.util.Objects;
import java.util.UUID;

public record SendMessageCommand (
    UUID tenantId,
    UUID senderId,
    UUID chatRoomId,
    UUID clientMessageId,
    String content,
    List<UUID> fileIds
) implements SendableCommand {
    public SendMessageCommand {
        Objects.requireNonNull(tenantId);
        Objects.requireNonNull(senderId);
        Objects.requireNonNull(chatRoomId);
        Objects.requireNonNull(clientMessageId);
        Objects.requireNonNull(content);
        fileIds = List.copyOf(fileIds);
    }

    /** 파일 없이 본문만 보낸다. */
    public SendMessageCommand(UUID tenantId, UUID senderId, UUID chatRoomId, UUID clientMessageId, String content) {
        this(tenantId, senderId, chatRoomId, clientMessageId, content, List.of());
    }
}
