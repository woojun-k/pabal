package com.polarishb.pabal.workspace.application.service;

import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;
import com.polarishb.pabal.workspace.application.port.out.authorization.WorkspacePermissionPort;
import com.polarishb.pabal.workspace.domain.exception.WorkspacePermissionDeniedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WorkspaceAuthorizationService {

    private final WorkspacePermissionPort permissionPort;

    public void require(UUID tenantId, UUID requesterId, UUID workspaceId, WorkspacePermission permission) {
        if (!permissionPort.hasPermission(tenantId, requesterId, workspaceId, permission)) {
            throw new WorkspacePermissionDeniedException(requesterId, workspaceId, permission.value());
        }
    }
}
