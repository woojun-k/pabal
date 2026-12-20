package com.polarishb.pabal.security.token;

import com.polarishb.pabal.security.properties.JwtSecurityProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Conditional;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
@Conditional(RefreshTokenIssuanceCondition.class)
class AccessTokenIssuer {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final JwtSecurityProperties jwtProperties;
    private final JwtEncoder jwtEncoder;

    AccessToken issue(
            UUID userId,
            UUID tenantId,
            String subject,
            JwtAuthorityClaims authorityClaims,
            Instant now
    ) {
        Instant expiresAt = now.plus(randomTtl());
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                .issuer(jwtProperties.issuerUri())
                .subject(subject)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .audience(List.of(jwtProperties.audience()))
                .claim(jwtProperties.userIdClaim(), userId.toString())
                .claim(jwtProperties.tenantIdClaim(), tenantId.toString())
                .claim(jwtProperties.principalClaim(), subject);

        if (!authorityClaims.scopes().isEmpty()) {
            claimsBuilder.claim("scope", String.join(" ", authorityClaims.scopes()));
        }
        if (!authorityClaims.roles().isEmpty()) {
            claimsBuilder.claim("roles", authorityClaims.roles());
        }
        if (!authorityClaims.permissions().isEmpty()) {
            claimsBuilder.claim("permissions", authorityClaims.permissions());
        }

        String tokenValue = jwtEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claimsBuilder.build())
        ).getTokenValue();
        return new AccessToken(tokenValue, expiresAt);
    }

    private Duration randomTtl() {
        Duration minTtl = jwtProperties.accessTokenMinTtl();
        Duration maxTtl = jwtProperties.accessTokenMaxTtl();
        if (maxTtl.compareTo(minTtl) < 0) {
            throw new IllegalStateException("Access token max TTL must be greater than or equal to min TTL");
        }
        long rangeSeconds = maxTtl.minus(minTtl).toSeconds();
        if (rangeSeconds == 0) {
            return minTtl;
        }
        long randomOffsetSeconds = SECURE_RANDOM.nextLong(rangeSeconds + 1);
        return minTtl.plusSeconds(randomOffsetSeconds);
    }

    record AccessToken(
            String tokenValue,
            Instant expiresAt
    ) {
    }
}
