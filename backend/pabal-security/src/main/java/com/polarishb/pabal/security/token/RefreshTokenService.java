package com.polarishb.pabal.security.token;

import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.time.ClockPort;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Conditional(RefreshTokenIssuanceCondition.class)
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int REFRESH_TOKEN_BYTE_LENGTH = 32;

    private final JwtSecurityProperties jwtProperties;
    private final AccessTokenIssuer accessTokenIssuer;
    private final RefreshTokenStore refreshTokenStore;
    private final RefreshTokenReplayPolicy replayPolicy;
    private final ClockPort clockPort;
    private final TransactionOperations transactions;

    @Transactional
    public IssuedTokenPair issueTokenPair(
            UUID userId,
            UUID tenantId,
            String subject,
            JwtAuthorityClaims authorityClaims
    ) {
        Objects.requireNonNull(userId, "userId must not be null");
        Objects.requireNonNull(tenantId, "tenantId must not be null");
        Objects.requireNonNull(subject, "subject must not be null");
        Objects.requireNonNull(authorityClaims, "authorityClaims must not be null");

        Instant now = clockPort.now();
        AccessTokenIssuer.AccessToken accessToken = accessTokenIssuer.issue(userId, tenantId, subject, authorityClaims, now);
        RefreshTokenIssue refreshToken = issueRefreshToken(userId, tenantId, subject, authorityClaims, now);

        return toTokenPair(accessToken, refreshToken);
    }

    public IssuedTokenPair refresh(String rawRefreshToken) {
        return refresh(rawRefreshToken, null);
    }

    public IssuedTokenPair refresh(String rawRefreshToken, String requestId) {
        try {
            return transactions.execute(status -> rotate(rawRefreshToken, requestId));
        } catch (RefreshTokenReuseException reuse) {
            // 회전 트랜잭션이 롤백되며 커넥션을 반납한 뒤 폐기한다. 중첩하면 풀이 포화됐을 때 폐기가 실패한다.
            transactions.executeWithoutResult(
                    status -> refreshTokenStore.revokeTokenFamily(reuse.reusedTokenId(), clockPort.now())
            );
            throw reuse;
        }
    }

    private IssuedTokenPair rotate(String rawRefreshToken, String requestId) {
        String tokenHash = RefreshTokenHash.of(rawRefreshToken);
        Optional<IssuedTokenPair> requestReplay = replayPolicy.findByRequest(tokenHash, requestId);
        if (requestReplay.isPresent()) {
            return requestReplay.get();
        }

        RefreshTokenRecord current = refreshTokenStore.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token was not found"));

        Instant now = clockPort.now();
        if (!current.isActive(now)) {
            Optional<IssuedTokenPair> graceReplay = replayPolicy.findWithinGrace(current, requestId, now);
            if (graceReplay.isPresent()) {
                return graceReplay.get();
            }
            String message = "Refresh token is expired or revoked";
            // Naturally expired tokens are not treated as token reuse compromise.
            if (current.revokedAt() != null && current.replacedByTokenId() != null) {
                throw new RefreshTokenReuseException(current.id(), message);
            }
            throw new InvalidRefreshTokenException(message);
        }

        RefreshTokenIssue next = issueRefreshToken(
                current.userId(),
                current.tenantId(),
                current.subject(),
                current.authorityClaims(),
                now
        );
        boolean revoked;
        try {
            revoked = refreshTokenStore.markUsedAndRevoke(current.id(), next.id(), now);
        } catch (RuntimeException ex) {
            revokePreIssuedRefreshToken(next.id(), now);
            throw ex;
        }
        if (!revoked) {
            revokePreIssuedRefreshToken(next.id(), now);
            Optional<IssuedTokenPair> graceReplay = refreshTokenStore.findByTokenHash(tokenHash)
                    .flatMap(updated -> replayPolicy.findWithinGrace(updated, requestId, now));
            if (graceReplay.isPresent()) {
                return graceReplay.get();
            }
            throw new RefreshTokenReuseException(current.id(), "Refresh token was already used");
        }

        AccessTokenIssuer.AccessToken accessToken = accessTokenIssuer.issue(
                current.userId(),
                current.tenantId(),
                current.subject(),
                current.authorityClaims(),
                now
        );

        IssuedTokenPair tokenPair = toTokenPair(accessToken, next);
        replayPolicy.save(current, requestId, tokenPair);
        return tokenPair;
    }

    @Transactional
    public void revoke(String rawRefreshToken) {
        String tokenHash = RefreshTokenHash.of(rawRefreshToken);
        refreshTokenStore.findByTokenHash(tokenHash)
                .ifPresent(token -> refreshTokenStore.revoke(token.id(), null, clockPort.now()));
    }

    @Transactional
    public void revokeUserTokens(UUID tenantId, UUID userId) {
        refreshTokenStore.revokeUserTokens(tenantId, userId, clockPort.now());
    }

    private IssuedTokenPair toTokenPair(AccessTokenIssuer.AccessToken accessToken, RefreshTokenIssue refreshToken) {
        return new IssuedTokenPair(
                "Bearer",
                accessToken.tokenValue(),
                accessToken.expiresAt(),
                refreshToken.rawToken(),
                refreshToken.expiresAt()
        );
    }

    private RefreshTokenIssue issueRefreshToken(
            UUID userId,
            UUID tenantId,
            String subject,
            JwtAuthorityClaims authorityClaims,
            Instant now
    ) {
        UUID id = UUID.randomUUID();
        String rawToken = newOpaqueToken();
        Instant expiresAt = now.plus(jwtProperties.refreshTokenTtl());
        RefreshTokenRecord record = new RefreshTokenRecord(
                id,
                RefreshTokenHash.of(rawToken),
                tenantId,
                userId,
                subject,
                authorityClaims,
                now,
                null,
                expiresAt,
                null,
                null
        );
        refreshTokenStore.save(record);
        return new RefreshTokenIssue(id, rawToken, expiresAt);
    }

    private String newOpaqueToken() {
        byte[] bytes = new byte[REFRESH_TOKEN_BYTE_LENGTH];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private void revokePreIssuedRefreshToken(UUID tokenId, Instant revokedAt) {
        try {
            refreshTokenStore.revoke(tokenId, null, revokedAt);
        } catch (RuntimeException ex) {
            log.warn("Failed to revoke pre-issued refresh token after refresh rotation failure", ex);
        }
    }

    private record RefreshTokenIssue(
            UUID id,
            String rawToken,
            Instant expiresAt
    ) {
    }
}
