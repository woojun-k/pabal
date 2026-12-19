package com.polarishb.pabal.workspace.domain.exception;

import com.polarishb.pabal.workspace.domain.exception.code.WorkspaceErrorCode;

import java.util.UUID;

public class WorkspaceMemberAlreadyActiveException extends WorkspaceException {

    public WorkspaceMemberAlreadyActiveException(UUID workspaceId, UUID userId) {
        super(
                WorkspaceErrorCode.WORKSPACE_MEMBER_ALREADY_ACTIVE,
                WorkspaceErrorCode.WORKSPACE_MEMBER_ALREADY_ACTIVE.getMessage(),
                payload(
                        entry("workspaceId", workspaceId),
                        entry("userId", userId)
                )
        );
    }
}
