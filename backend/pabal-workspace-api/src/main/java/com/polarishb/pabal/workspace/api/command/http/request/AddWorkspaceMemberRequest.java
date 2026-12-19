package com.polarishb.pabal.workspace.api.command.http.request;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AddWorkspaceMemberRequest(
        @NotNull
        UUID userId
) {
}
