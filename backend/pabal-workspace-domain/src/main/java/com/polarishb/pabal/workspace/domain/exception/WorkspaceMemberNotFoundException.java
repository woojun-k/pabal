package com.polarishb.pabal.workspace.domain.exception;

import com.polarishb.pabal.workspace.domain.exception.code.WorkspaceErrorCode;

import java.util.UUID;

public class WorkspaceMemberNotFoundException extends WorkspaceException {

    public WorkspaceMemberNotFoundException(UUID workspaceId, UUID userId) {
        super(
                WorkspaceErrorCode.WORKSPACE_MEMBER_NOT_FOUND,
                WorkspaceErrorCode.WORKSPACE_MEMBER_NOT_FOUND.getMessage(),
                payload(
                        entry("workspaceId", workspaceId),
                        entry("userId", userId)
                )
        );
    }
}
