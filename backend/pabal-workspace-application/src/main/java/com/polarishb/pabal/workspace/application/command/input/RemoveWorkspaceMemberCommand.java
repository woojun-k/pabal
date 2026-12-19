package com.polarishb.pabal.workspace.application.command.input;

import com.polarishb.pabal.common.cqrs.Command;

import java.util.Objects;
import java.util.UUID;

public record RemoveWorkspaceMemberCommand(
        UUID tenantId,
        UUID requesterId,
        UUID workspaceId,
        UUID userId
) implements Command {
    public RemoveWorkspaceMemberCommand {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(requesterId, "requesterId must not be null");
        Objects.requireNonNull(workspaceId, "workspaceId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");
    }
}
