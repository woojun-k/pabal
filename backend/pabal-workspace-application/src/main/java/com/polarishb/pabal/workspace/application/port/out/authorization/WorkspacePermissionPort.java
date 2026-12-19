package com.polarishb.pabal.workspace.application.port.out.authorization;

import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;

import java.util.UUID;

public interface WorkspacePermissionPort {

    boolean hasPermission(UUID tenantId, UUID requesterId, UUID workspaceId, WorkspacePermission permission);
}
