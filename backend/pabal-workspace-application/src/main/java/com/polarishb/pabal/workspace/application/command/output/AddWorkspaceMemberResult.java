package com.polarishb.pabal.workspace.application.command.output;

import java.time.Instant;
import java.util.UUID;

public record AddWorkspaceMemberResult(
        UUID workspaceId,
        UUID userId,
        String role,
        Instant joinedAt
) {
}
