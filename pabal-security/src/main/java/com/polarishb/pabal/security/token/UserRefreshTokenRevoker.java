package com.polarishb.pabal.security.token;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.UUID;

@Component
public class UserRefreshTokenRevoker {

    private final ObjectProvider<RefreshTokenService> refreshTokenServiceProvider;

    public UserRefreshTokenRevoker(ObjectProvider<RefreshTokenService> refreshTokenServiceProvider) {
        this.refreshTokenServiceProvider = Objects.requireNonNull(
                refreshTokenServiceProvider,
                "refreshTokenServiceProvider must not be null"
        );
    }

    /**
     * Returns {@code false} in external IdP mode, where refresh token lifecycle belongs to the IdP.
     */
    public boolean revokeUserTokens(UUID tenantId, UUID userId) {
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(userId, "userId must not be null");

        RefreshTokenService refreshTokenService = refreshTokenServiceProvider.getIfAvailable();
        if (refreshTokenService == null) {
            return false;
        }
        refreshTokenService.revokeUserTokens(tenantId, userId);
        return true;
    }
}
