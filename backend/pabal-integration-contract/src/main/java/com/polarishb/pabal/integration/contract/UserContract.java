package com.polarishb.pabal.integration.contract;

import com.polarishb.pabal.integration.contract.dto.UserInfo;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface UserContract {
    boolean existsUserInTenant(UUID userId, UUID tenantId);
    Set<UUID> findActiveUserIdsInTenant(UUID tenantId, Set<UUID> userIds);

    /**
     * 사용자 이름. 과거 대화에도 이름을 표시해야 하므로 비활성 사용자를 포함하고, tenant에 없는 ID는 결과에서 뺀다.
     */
    Map<UUID, String> findUserNamesInTenant(UUID tenantId, Set<UUID> userIds);
    UserInfo getUserInfo(UUID userId);
}
