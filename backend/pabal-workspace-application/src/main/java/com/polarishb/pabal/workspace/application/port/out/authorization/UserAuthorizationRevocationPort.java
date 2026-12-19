package com.polarishb.pabal.workspace.application.port.out.authorization;

import java.util.UUID;

public interface UserAuthorizationRevocationPort {

    /**
     * 역할을 잃은 사용자의 권한 cache를 지우고 refresh token을 폐기한다.
     */
    void revoke(UUID tenantId, UUID userId);
}
