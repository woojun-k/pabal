package com.polarishb.pabal.workspace.contract.persistence;

import com.polarishb.pabal.workspace.domain.model.Workspace;

import java.util.Objects;

public record PersistedWorkspace(
        Workspace workspace,
        WorkspaceState state
) {
    public PersistedWorkspace {
        Objects.requireNonNull(workspace);
        Objects.requireNonNull(state);
        if (!Objects.equals(workspace.getId(), state.id())) {
            throw new IllegalArgumentException("workspace id must match persisted state id");
        }
        if (!Objects.equals(workspace.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("workspace tenantId must match persisted state tenantId");
        }
    }

    /**
     * state는 조회 당시 version을 담은 optimistic lock 기준점이므로 전이 후에도 바꾸지 않는다.
     */
    public PersistedWorkspace withWorkspace(Workspace next) {
        Objects.requireNonNull(next);
        if (!Objects.equals(next.getId(), state.id())) {
            throw new IllegalArgumentException("workspace id must match persisted state id");
        }
        if (!Objects.equals(next.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("workspace tenantId must match persisted state tenantId");
        }
        return new PersistedWorkspace(next, state);
    }
}
