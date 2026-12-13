package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;
import com.polarishb.pabal.messenger.domain.model.type.TypingStatus;

import java.util.UUID;

public record SendTypingCommand(
    UUID tenantId,
    UUID chatRoomId,
    UUID userId,
    String status
) implements Command {

    public static SendTypingCommand started(UUID tenantId, UUID chatRoomId, UUID userId) {
        return new SendTypingCommand(tenantId, chatRoomId, userId, TypingStatus.STARTED.name());
    }

    public static SendTypingCommand stopped(UUID tenantId, UUID chatRoomId, UUID userId) {
        return new SendTypingCommand(tenantId, chatRoomId, userId, TypingStatus.STOPPED.name());
    }
}
