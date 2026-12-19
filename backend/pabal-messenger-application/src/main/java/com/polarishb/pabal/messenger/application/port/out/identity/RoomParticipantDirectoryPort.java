package com.polarishb.pabal.messenger.application.port.out.identity;

import java.util.Map;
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

    /**
     * 채널에 참여시킬 활성 workspace 멤버를 transaction이 끝날 때까지 고정한다.
     * 내보내기가 참여를 보지 못하고 커밋되면, 다시 추가했을 때 그 채널이 열린다.
     *
     * @return 고정한 활성 멤버
     */
    Set<UUID> lockWorkspaceMembers(UUID tenantId, UUID workspaceId, Set<UUID> userIds);

    /**
     * 화면에 표시할 이름. 비활성 사용자도 포함하고, tenant에 없는 사용자는 결과에서 뺀다.
     */
    Map<UUID, String> findDisplayNames(UUID tenantId, Set<UUID> userIds);
}
