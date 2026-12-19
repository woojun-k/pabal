package com.polarishb.pabal.workspace.application.port.out.persistence;

import com.polarishb.pabal.workspace.contract.persistence.PersistedWorkspace;
import com.polarishb.pabal.workspace.contract.persistence.WorkspaceState;

import java.util.Optional;
import java.util.UUID;

public interface WorkspaceRepository {
    PersistedWorkspace append(PersistedWorkspace workspace);
    PersistedWorkspace update(PersistedWorkspace workspace);
    Optional<PersistedWorkspace> findByTenantIdAndId(UUID tenantId, UUID workspaceId);
    Optional<WorkspaceState> findStateByTenantIdAndId(UUID tenantId, UUID workspaceId);

    /**
     * 활성 workspace 행을 트랜잭션이 끝날 때까지 잠근다. 멤버를 바꾸는 요청은 먼저 이 잠금을 얻는다.
     *
     * @return 활성 workspace가 없으면 {@code false}
     */
    boolean lockActive(UUID tenantId, UUID workspaceId);
    boolean existsActiveByTenantIdAndId(UUID tenantId, UUID workspaceId);
}
