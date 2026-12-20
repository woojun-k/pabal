package com.polarishb.pabal.messenger.application.command;

import java.util.List;
import com.polarishb.pabal.common.cqrs.Command;

import java.util.UUID;

public interface SendableCommand extends Command {
    UUID tenantId();
    UUID chatRoomId();
    UUID senderId();
    UUID clientMessageId();
    String content();
    List<UUID> fileIds();
}
