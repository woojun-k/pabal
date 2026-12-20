package com.polarishb.pabal.security.token;

import com.polarishb.pabal.common.util.Sha256;
import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import com.polarishb.pabal.security.properties.RefreshTokenReplayProperties;
import com.polarishb.pabal.security.time.ClockPort;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Conditional(RefreshTokenIssuanceCondition.class)
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int REFRESH_TOKEN_BYTE_LENGTH = 32;
    private static final int REFRESH_TOKEN_LENGTH = 43;
    private static final int MAX_REQUEST_ID_LENGTH = 128;
    private static final Pattern REFRESH_TOKEN_PATTERN =
            Pattern.compile("[A-Za-z0-9_-]{" + REFRESH_TOKEN_LENGTH + "}");

    private final JwtSecurityProperties jwtProperties;
    private final RefreshTokenReplayProperties replayProperties;
    private final AccessTokenIssuer accessTokenIssuer;
    private final RefreshTokenStore refreshTokenStore;
    private final RefreshTokenReplayCache replayCache;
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
        String tokenHash = hash(rawRefreshToken);
        Optional<String> normalizedRequestId = normalizeRequestId(requestId);
        Optional<IssuedTokenPair> requestReplay = normalizedRequestId
                .flatMap(id -> replayCache.findByRequest(tokenHash, id))
                .filter(replay -> isReplayable(replay, clockPort.now()));
        if (requestReplay.isPresent()) {
            return requestReplay.get();
        }

        RefreshTokenRecord current = refreshTokenStore.findByTokenHash(tokenHash)
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token was not found"));

        Instant now = clockPort.now();
        if (!current.isActive(now)) {
            Optional<IssuedTokenPair> graceReplay = replayWithinGrace(current, now, tokenHash, normalizedRequestId);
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
                    .flatMap(updated -> replayWithinGrace(updated, now, tokenHash, normalizedRequestId));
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
        cacheReplay(current.id(), tokenHash, normalizedRequestId, tokenPair);
        return tokenPair;
    }

    @Transactional
    public void revoke(String rawRefreshToken) {
        String tokenHash = hash(rawRefreshToken);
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
                hash(rawToken),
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

    private String hash(String rawToken) {
        validateRefreshTokenFormat(rawToken);
        return Sha256.hex(rawToken);
    }

    private void validateRefreshTokenFormat(String rawToken) {
        if (rawToken == null || !REFRESH_TOKEN_PATTERN.matcher(rawToken).matches()) {
            throw new InvalidRefreshTokenException("Invalid refresh token format");
        }
    }

    private Optional<String> normalizeRequestId(String requestId) {
        if (requestId == null) {
            return Optional.empty();
        }
        String normalized = requestId.trim();
        if (normalized.isBlank() || normalized.length() > MAX_REQUEST_ID_LENGTH) {
            return Optional.empty();
        }
        boolean hasControlCharacter = normalized.chars().anyMatch(Character::isISOControl);
        return hasControlCharacter ? Optional.empty() : Optional.of(normalized);
    }

    private Optional<IssuedTokenPair> replayWithinGrace(
            RefreshTokenRecord token,
            Instant now,
            String refreshTokenHash,
            Optional<String> requestId
    ) {
        if (!isGraceReplayAllowed(token, now)) {
            return Optional.empty();
        }
        IssuedTokenPair replay = replayCache.findByUsedToken(token.id())
                .filter(cached -> isReplayable(cached, now))
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token replay is not available"));
        cacheRequestReplay(refreshTokenHash, requestId, replay);
        return Optional.of(replay);
    }

    /**
     * 캐시는 커밋 전에 기록되므로 힌트일 뿐이다. 롤백됐거나 이후 폐기된 토큰을 돌려주지 않도록 DB에서 유효성을 확인한다.
     */
    private boolean isReplayable(IssuedTokenPair replay, Instant now) {
        return refreshTokenStore.findByTokenHash(hash(replay.refreshToken()))
                .filter(token -> token.isActive(now))
                .isPresent();
    }

    private boolean isGraceReplayAllowed(RefreshTokenRecord token, Instant now) {
        Duration gracePeriod = replayProperties.reuseGracePeriod();
        return !gracePeriod.isZero()
                && token.usedAt() != null
                && token.replacedByTokenId() != null
                && !now.isAfter(token.usedAt().plus(gracePeriod));
    }

    private void cacheReplay(
            UUID usedTokenId,
            String refreshTokenHash,
            Optional<String> requestId,
            IssuedTokenPair tokenPair
    ) {
        replayCache.saveByUsedToken(usedTokenId, tokenPair, replayProperties.reuseGracePeriod());
        cacheRequestReplay(refreshTokenHash, requestId, tokenPair);
    }

    private void cacheRequestReplay(
            String refreshTokenHash,
            Optional<String> requestId,
            IssuedTokenPair tokenPair
    ) {
        requestId.ifPresent(id -> replayCache.saveByRequest(
                refreshTokenHash,
                id,
                tokenPair,
                replayProperties.requestIdempotencyTtl()
        ));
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
