package com.polarishb.pabal.security.token;

import com.polarishb.pabal.security.properties.RefreshTokenReplayProperties;
import com.polarishb.pabal.security.time.ClockPort;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * 이미 회전한 refresh token이 다시 왔을 때 앞서 발급한 token pair를 돌려줄지 정한다.
 */
@Component
@RequiredArgsConstructor
@Conditional(RefreshTokenIssuanceCondition.class)
class RefreshTokenReplayPolicy {

    private static final int MAX_REQUEST_ID_LENGTH = 128;

    private final RefreshTokenReplayProperties replayProperties;
    private final RefreshTokenReplayCache replayCache;
    private final RefreshTokenStore refreshTokenStore;
    private final ClockPort clockPort;

    Optional<IssuedTokenPair> findByRequest(String refreshTokenHash, String requestId) {
        return normalizeRequestId(requestId)
                .flatMap(id -> replayCache.findByRequest(refreshTokenHash, id))
                .filter(replay -> isReplayable(replay, clockPort.now()));
    }

    Optional<IssuedTokenPair> findWithinGrace(RefreshTokenRecord token, String requestId, Instant now) {
        if (!isGraceReplayAllowed(token, now)) {
            return Optional.empty();
        }
        IssuedTokenPair replay = replayCache.findByUsedToken(token.id())
                .filter(cached -> isReplayable(cached, now))
                .orElseThrow(() -> new InvalidRefreshTokenException("Refresh token replay is not available"));
        saveByRequest(token, requestId, replay);
        return Optional.of(replay);
    }

    void save(RefreshTokenRecord usedToken, String requestId, IssuedTokenPair tokenPair) {
        replayCache.saveByUsedToken(usedToken.id(), tokenPair, replayProperties.reuseGracePeriod());
        saveByRequest(usedToken, requestId, tokenPair);
    }

    private void saveByRequest(RefreshTokenRecord usedToken, String requestId, IssuedTokenPair tokenPair) {
        normalizeRequestId(requestId).ifPresent(id -> replayCache.saveByRequest(
                usedToken.tokenHash(),
                id,
                tokenPair,
                replayProperties.requestIdempotencyTtl()
        ));
    }

    /**
     * 캐시는 커밋 전에 기록되므로 힌트일 뿐이다. 롤백됐거나 이후 폐기된 토큰을 돌려주지 않도록 DB에서 유효성을 확인한다.
     */
    private boolean isReplayable(IssuedTokenPair replay, Instant now) {
        return refreshTokenStore.findByTokenHash(RefreshTokenHash.of(replay.refreshToken()))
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

    private static Optional<String> normalizeRequestId(String requestId) {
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
}
