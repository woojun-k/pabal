package com.polarishb.pabal.integration.contract;

import java.util.UUID;

public interface MessengerContract {

    /**
     * workspace에서 나간 사용자를 그 workspace의 모든 채널에서 내보낸다. 호출한 쪽의 transaction에 참여한다.
     */
    void leaveWorkspaceChannels(UUID tenantId, UUID workspaceId, UUID userId);
}
