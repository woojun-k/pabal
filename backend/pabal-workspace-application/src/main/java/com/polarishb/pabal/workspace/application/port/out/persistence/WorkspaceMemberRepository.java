package com.polarishb.pabal.workspace.application.port.out.persistence;

import com.polarishb.pabal.workspace.contract.persistence.PersistedWorkspaceMember;
import com.polarishb.pabal.workspace.domain.model.type.WorkspaceRole;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface WorkspaceMemberRepository {
    PersistedWorkspaceMember append(PersistedWorkspaceMember member);
    PersistedWorkspaceMember update(PersistedWorkspaceMember member);

    /** 나간 멤버도 포함한다. */
    Optional<PersistedWorkspaceMember> findByTenantIdAndWorkspaceIdAndUserId(UUID tenantId, UUID workspaceId, UUID userId);
    boolean existsAnotherActiveOwner(UUID tenantId, UUID workspaceId, UUID userId);
    boolean existsActiveMember(UUID tenantId, UUID workspaceId, UUID userId);
    Set<UUID> findActiveUserIds(UUID tenantId, UUID workspaceId, Set<UUID> userIds);

    /**
     * 활성 멤버 행을 공유 잠금으로 고정한다. 트랜잭션이 끝날 때까지 내보내기가 커밋될 수 없다.
     *
     * @return 잠근 활성 멤버의 사용자 ID
     */
    Set<UUID> lockActiveMembers(UUID tenantId, UUID workspaceId, Set<UUID> userIds);
    Optional<WorkspaceRole> findActiveRole(UUID tenantId, UUID workspaceId, UUID userId);
}
