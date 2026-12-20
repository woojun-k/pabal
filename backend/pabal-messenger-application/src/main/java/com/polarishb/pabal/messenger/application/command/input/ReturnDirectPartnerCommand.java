package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

import java.util.UUID;

public record ReturnDirectPartnerCommand(
        UUID tenantId,
        UUID chatRoomId,
        UUID senderId,
        UUID clientMessageId
) implements Command {
}
