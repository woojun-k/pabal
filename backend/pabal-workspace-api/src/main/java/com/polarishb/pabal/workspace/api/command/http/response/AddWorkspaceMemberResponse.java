package com.polarishb.pabal.workspace.api.command.http.response;

import java.time.Instant;
import java.util.UUID;

public record AddWorkspaceMemberResponse(
        UUID workspaceId,
        UUID userId,
        String role,
        Instant joinedAt
) {
}
