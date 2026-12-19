package com.polarishb.pabal.messenger.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

import java.util.Objects;
import java.util.UUID;

public record LeaveWorkspaceChannelsCommand(
        UUID tenantId,
        UUID workspaceId,
        UUID userId
) implements Command {
    public LeaveWorkspaceChannelsCommand {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(workspaceId, "workspaceId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
    }
}
