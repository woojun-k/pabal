package com.polarishb.pabal.security.token;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Conditional(RefreshTokenIssuanceCondition.class)
public class RefreshTokenFamilyRevocationService {

    private final RefreshTokenStore refreshTokenStore;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revokeTokenFamily(UUID rootTokenId, Instant revokedAt) {
        refreshTokenStore.revokeTokenFamily(rootTokenId, revokedAt);
    }
}
