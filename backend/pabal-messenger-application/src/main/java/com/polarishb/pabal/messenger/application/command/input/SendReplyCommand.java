package com.polarishb.pabal.messenger.application.command.input;

import java.util.List;
import com.polarishb.pabal.messenger.application.command.SendableCommand;

import java.util.UUID;

public record SendReplyCommand(
    UUID tenantId,
    UUID senderId,
    UUID chatRoomId,
    UUID clientMessageId,
    UUID replyToMessageId,
    String content,
    List<UUID> fileIds
) implements SendableCommand {

    public SendReplyCommand {
        fileIds = List.copyOf(fileIds);
    }

    /** 파일 없이 본문만 보낸다. */
    public SendReplyCommand(
            UUID tenantId,
            UUID senderId,
            UUID chatRoomId,
            UUID clientMessageId,
            UUID replyToMessageId,
            String content
    ) {
        this(tenantId, senderId, chatRoomId, clientMessageId, replyToMessageId, content, List.of());
    }
}
