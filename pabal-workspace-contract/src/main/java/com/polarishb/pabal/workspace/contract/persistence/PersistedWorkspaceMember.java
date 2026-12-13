package com.polarishb.pabal.workspace.contract.persistence;

import com.polarishb.pabal.workspace.domain.model.WorkspaceMember;

import java.util.Objects;

public record PersistedWorkspaceMember(
        WorkspaceMember member,
        WorkspaceMemberState state
) {
    public PersistedWorkspaceMember {
        Objects.requireNonNull(member);
        Objects.requireNonNull(state);
        if (!Objects.equals(member.getId(), state.id())) {
            throw new IllegalArgumentException("member id must match persisted state id");
        }
        if (!Objects.equals(member.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("member tenantId must match persisted state tenantId");
        }
        if (!Objects.equals(member.getWorkspaceId(), state.workspaceId())) {
            throw new IllegalArgumentException("member workspaceId must match persisted state workspaceId");
        }
        if (!Objects.equals(member.getUserId(), state.userId())) {
            throw new IllegalArgumentException("member userId must match persisted state userId");
        }
    }

    /**
     * state는 조회 당시 version을 담은 optimistic lock 기준점이므로 전이 후에도 바꾸지 않는다.
     */
    public PersistedWorkspaceMember withMember(WorkspaceMember next) {
        Objects.requireNonNull(next);
        if (!Objects.equals(next.getId(), state.id())) {
            throw new IllegalArgumentException("member id must match persisted state id");
        }
        if (!Objects.equals(next.getTenantId(), state.tenantId())) {
            throw new IllegalArgumentException("member tenantId must match persisted state tenantId");
        }
        if (!Objects.equals(next.getWorkspaceId(), state.workspaceId())) {
            throw new IllegalArgumentException("member workspaceId must match persisted state workspaceId");
        }
        if (!Objects.equals(next.getUserId(), state.userId())) {
            throw new IllegalArgumentException("member userId must match persisted state userId");
        }
        return new PersistedWorkspaceMember(next, state);
    }
}
