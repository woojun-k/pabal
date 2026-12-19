package com.polarishb.pabal.integration.contract;

import com.polarishb.pabal.integration.contract.dto.WorkspaceMemberRole;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface WorkspaceContract {
    boolean existsActiveMember(UUID tenantId, UUID workspaceId, UUID userId);
    Set<UUID> findActiveMemberIds(UUID tenantId, UUID workspaceId, Set<UUID> userIds);

    /**
     * 활성 멤버를 호출한 쪽의 transaction이 끝날 때까지 공유 잠금으로 고정한다. 그동안 내보내기는 커밋될 수 없다.
     *
     * @return 잠근 활성 멤버. 이미 나간 사용자는 빠진다
     */
    Set<UUID> lockActiveMembers(UUID tenantId, UUID workspaceId, Set<UUID> userIds);
    Optional<WorkspaceMemberRole> findActiveMemberRole(UUID tenantId, UUID workspaceId, UUID userId);
}
