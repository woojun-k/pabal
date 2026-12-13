package com.polarishb.pabal.security;

import com.polarishb.pabal.security.config.InternalJwtIssuerProperties;
import com.polarishb.pabal.security.token.InvalidRefreshTokenException;
import com.polarishb.pabal.security.token.IssuedTokenPair;
import com.polarishb.pabal.security.token.JwtAuthorityClaims;
import com.polarishb.pabal.security.token.RefreshTokenService;
import com.polarishb.pabal.security.token.UserRefreshTokenRevoker;
import com.polarishb.pabal.support.PabalSpringBootIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PabalSpringBootIntegrationTest
class RefreshTokenIssuerIntegrationTest {

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private UserRefreshTokenRevoker userRefreshTokenRevoker;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private InternalJwtIssuerProperties internalJwtIssuerProperties;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void test_profile_uses_internal_issuer_so_issued_access_token_is_accepted_by_resource_server_decoder() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();

        IssuedTokenPair tokenPair = refreshTokenService.issueTokenPair(userId, tenantId, userId.toString(), noClaims());

        Jwt decoded = jwtDecoder.decode(tokenPair.accessToken());
        assertThat(decoded.getHeaders()).containsEntry("kid", internalJwtIssuerProperties.signingKeyId());
        assertThat(decoded.getClaimAsString("tenant_id")).isEqualTo(tenantId.toString());
    }

    @Test
    void reuse_detection_persists_family_revocation_after_refresh_transaction_rolls_back() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        IssuedTokenPair original = refreshTokenService.issueTokenPair(userId, tenantId, userId.toString(), noClaims());
        IssuedTokenPair rotated = refreshTokenService.refresh(original.refreshToken());
        moveUsedAtOutsideGracePeriod(original.refreshToken());

        assertThatThrownBy(() -> refreshTokenService.refresh(original.refreshToken()))
                .isInstanceOf(InvalidRefreshTokenException.class);

        assertThat(revokedAt(rotated.refreshToken())).isNotNull();
        assertThatThrownBy(() -> refreshTokenService.refresh(rotated.refreshToken()))
                .isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void retry_after_rolled_back_rotation_issues_token_that_exists_in_store() {
        UUID userId = UUID.randomUUID();
        IssuedTokenPair original = refreshTokenService.issueTokenPair(userId, UUID.randomUUID(), userId.toString(), noClaims());
        String requestId = UUID.randomUUID().toString();
        IssuedTokenPair rolledBack = new TransactionTemplate(transactionManager).execute(status -> {
            IssuedTokenPair rotated = refreshTokenService.refresh(original.refreshToken(), requestId);
            status.setRollbackOnly();
            return rotated;
        });

        IssuedTokenPair retried = refreshTokenService.refresh(original.refreshToken(), requestId);

        assertThat(retried.refreshToken()).isNotEqualTo(rolledBack.refreshToken());
        assertThat(refreshTokenService.refresh(original.refreshToken(), requestId)).isEqualTo(retried);
        assertThat(refreshTokenService.refresh(retried.refreshToken()).refreshToken()).isNotBlank();
    }

    @Test
    void user_refresh_token_revoker_revokes_all_active_tokens_in_internal_issuer_mode() {
        UUID userId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        IssuedTokenPair tokenPair = refreshTokenService.issueTokenPair(userId, tenantId, userId.toString(), noClaims());

        assertThat(userRefreshTokenRevoker.revokeUserTokens(tenantId, userId)).isTrue();

        assertThat(revokedAt(tokenPair.refreshToken())).isNotNull();
    }

    private void moveUsedAtOutsideGracePeriod(String rawRefreshToken) {
        Instant usedAt = Instant.now().minus(Duration.ofMinutes(10));
        JdbcClient.create(dataSource)
                .sql("""
                        UPDATE security_refresh_token
                        SET issued_at = :issuedAt, used_at = :usedAt, revoked_at = :usedAt
                        WHERE token_hash = :tokenHash
                        """)
                .param("issuedAt", Timestamp.from(usedAt.minus(Duration.ofMinutes(1))))
                .param("usedAt", Timestamp.from(usedAt))
                .param("tokenHash", hash(rawRefreshToken))
                .update();
    }

    private Timestamp revokedAt(String rawRefreshToken) {
        return JdbcClient.create(dataSource)
                .sql("SELECT revoked_at FROM security_refresh_token WHERE token_hash = :tokenHash")
                .param("tokenHash", hash(rawRefreshToken))
                .query(Timestamp.class)
                .optional()
                .orElse(null);
    }

    private static JwtAuthorityClaims noClaims() {
        return JwtAuthorityClaims.of(List.of(), List.of(), List.of());
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}
