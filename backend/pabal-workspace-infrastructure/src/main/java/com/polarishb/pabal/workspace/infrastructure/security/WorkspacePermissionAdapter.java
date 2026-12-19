package com.polarishb.pabal.workspace.infrastructure.security;

import com.polarishb.pabal.authorization.PermissionAuthorityMatcher;
import com.polarishb.pabal.authorization.RbacPermissionStore;
import com.polarishb.pabal.common.authorization.AuthorizationScope;
import com.polarishb.pabal.security.context.CurrentAuthentication;
import com.polarishb.pabal.security.context.CurrentAuthenticationProvider;
import com.polarishb.pabal.workspace.application.authorization.WorkspacePermission;
import com.polarishb.pabal.workspace.application.port.out.authorization.WorkspacePermissionPort;
import com.polarishb.pabal.workspace.application.port.out.persistence.WorkspaceMemberRepository;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class WorkspacePermissionAdapter implements WorkspacePermissionPort {

    private static final Set<WorkspacePermission> OWNER_PERMISSIONS = EnumSet.of(
            WorkspacePermission.WORKSPACE_MEMBER_INVITE,
            WorkspacePermission.WORKSPACE_MEMBER_REMOVE,
            WorkspacePermission.WORKSPACE_MEMBER_ADMIN_REMOVE
    );
    private static final Map<WorkspaceRole, Set<WorkspacePermission>> PERMISSIONS_BY_ROLE = Map.of(
            WorkspaceRole.OWNER, OWNER_PERMISSIONS,
            WorkspaceRole.ADMIN, EnumSet.of(
                    WorkspacePermission.WORKSPACE_MEMBER_INVITE,
                    WorkspacePermission.WORKSPACE_MEMBER_REMOVE
            ),
            WorkspaceRole.MEMBER, EnumSet.noneOf(WorkspacePermission.class)
    );

    private final CurrentAuthenticationProvider currentAuthenticationProvider;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final PermissionAuthorityMatcher permissionAuthorityMatcher;
    private final RbacPermissionStore rbacPermissionStore;

    @Override
    public boolean hasPermission(UUID tenantId, UUID requesterId, UUID workspaceId, WorkspacePermission permission) {
        List<AuthorizationScope> scopes = List.of(
                AuthorizationScope.of("tenant", tenantId),
                AuthorizationScope.of("user", requesterId),
                AuthorizationScope.of("workspace", workspaceId)
        );
        return currentAuthenticationProvider.currentAuthentication()
                .filter(authentication -> authentication.principal().tenantId().equals(tenantId)
                        && authentication.principal().userId().equals(requesterId))
                .map(CurrentAuthentication::authorities)
                .filter(authorities -> permissionAuthorityMatcher.hasPermission(authorities, permission, scopes)
                        || hasRolePermission(authorities, tenantId, workspaceId, permission)
                        || permissionAuthorityMatcher.hasPermission(
                                rbacPermissionStore.findPermissionValues(tenantId, requesterId), permission, scopes)
                        || workspaceMemberRepository.findActiveRole(tenantId, workspaceId, requesterId)
                                .filter(role -> PERMISSIONS_BY_ROLE.get(role).contains(permission))
                                .isPresent())
                .isPresent();
    }

    private boolean hasRolePermission(
            Set<String> authorities,
            UUID tenantId,
            UUID workspaceId,
            WorkspacePermission permission
    ) {
        return permissionAuthorityMatcher.hasTenantAdminRole(authorities, tenantId)
                && OWNER_PERMISSIONS.contains(permission)
                || PERMISSIONS_BY_ROLE.entrySet().stream()
                        .filter(entry -> entry.getValue().contains(permission))
                        .anyMatch(entry -> permissionAuthorityMatcher.hasWorkspaceRole(
                                authorities, workspaceId, entry.getKey().name()));
    }
}
