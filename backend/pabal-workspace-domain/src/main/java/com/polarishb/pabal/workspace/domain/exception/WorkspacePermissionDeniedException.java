package com.polarishb.pabal.workspace.domain.exception;

import com.polarishb.pabal.workspace.domain.exception.code.WorkspaceErrorCode;

import java.util.UUID;

public class WorkspacePermissionDeniedException extends WorkspaceException {

    public WorkspacePermissionDeniedException(UUID requesterId, UUID workspaceId, String permission) {
        super(
                WorkspaceErrorCode.WORKSPACE_PERMISSION_DENIED,
                WorkspaceErrorCode.WORKSPACE_PERMISSION_DENIED.getMessage(),
                payload(
                        entry("requesterId", requesterId),
                        entry("workspaceId", workspaceId),
                        entry("permission", permission)
                )
        );
    }
}
