package com.polarishb.pabal.messenger.application.port.out.identity;

import java.util.Set;
import java.util.UUID;

public interface RoomParticipantDirectoryPort {

    boolean existsActiveTenantMember(UUID tenantId, UUID userId);

    /**
     * 방에 참여하고 내용을 볼 자격. 활성 tenant 사용자여야 하고, 채널이면 해당 workspace의 활성 멤버여야 한다.
     *
     * @param workspaceId 채널이 아니면 {@code null}
     */
    boolean isEligibleParticipant(UUID tenantId, UUID workspaceId, UUID userId);

    Set<UUID> findTenantMemberIds(UUID tenantId, Set<UUID> userIds);

    Set<UUID> findWorkspaceMemberIds(UUID tenantId, UUID workspaceId, Set<UUID> userIds);
}
