package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

import java.util.UUID;

/**
 * @param reacted 반응을 남기면 {@code true}, 취소하면 {@code false}
 */
public record SetMessageReactionCommand(
        UUID tenantId,
        UUID chatRoomId,
        UUID messageId,
        UUID userId,
        String emoji,
        boolean reacted
) implements Command {
}
