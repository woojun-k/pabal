package com.polarishb.pabal.security;

import com.polarishb.pabal.PabalApplication;
import com.polarishb.pabal.security.token.InvalidRefreshTokenException;
import com.polarishb.pabal.security.token.IssuedTokenPair;
import com.polarishb.pabal.security.token.JwtAuthorityClaims;
import com.polarishb.pabal.security.token.RefreshTokenService;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 재사용 감지가 커넥션을 중첩 점유하지 않는지 검증한다. 풀 크기가 1이므로 중첩하면 토큰 family가 폐기되지 않는다.
 */
@PabalSpringBootIntegrationTest(
        classes = PabalApplication.class,
        properties = {
                "spring.datasource.hikari.maximum-pool-size=1",
                "spring.datasource.hikari.connection-timeout=2000",
                "pabal.security.refresh-token.reuse-grace-period=0s"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RefreshTokenReuseConnectionUsageIntegrationTest {

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Test
    void reuse_revokes_token_family_with_a_single_pooled_connection() {
        UUID userId = UUID.randomUUID();
        IssuedTokenPair original = refreshTokenService.issueTokenPair(
                userId,
                UUID.randomUUID(),
                userId.toString(),
                JwtAuthorityClaims.empty()
        );
        IssuedTokenPair rotated = refreshTokenService.refresh(original.refreshToken());

        assertThatThrownBy(() -> refreshTokenService.refresh(original.refreshToken()))
                .isInstanceOf(InvalidRefreshTokenException.class);

        assertThatThrownBy(() -> refreshTokenService.refresh(rotated.refreshToken()))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }
}
