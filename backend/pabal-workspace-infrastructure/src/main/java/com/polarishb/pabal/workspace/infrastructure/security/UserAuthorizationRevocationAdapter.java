package com.polarishb.pabal.workspace.infrastructure.security;

import com.polarishb.pabal.authorization.RbacPermissionStore;
import com.polarishb.pabal.security.token.UserRefreshTokenRevoker;
import com.polarishb.pabal.workspace.application.port.out.authorization.UserAuthorizationRevocationPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
public class UserAuthorizationRevocationAdapter implements UserAuthorizationRevocationPort {

    private final RbacPermissionStore rbacPermissionStore;
    private final UserRefreshTokenRevoker userRefreshTokenRevoker;

    @Override
    public void revoke(UUID tenantId, UUID userId) {
        rbacPermissionStore.evictPermissionValues(tenantId, userId);
        userRefreshTokenRevoker.revokeUserTokens(tenantId, userId);
    }
}
