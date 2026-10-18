package com.polarishb.pabal.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "pabal.security.jwt.internal-issuer")
public record InternalJwtIssuerProperties(
        boolean enabled,
        String signingKeyId,
        String signingMaterial,
        List<VerificationKey> previousVerificationKeys
) {

    public static final String DEFAULT_SIGNING_KEY_ID = "pabal-internal-hs256";

    public InternalJwtIssuerProperties {
        if (signingKeyId == null || signingKeyId.isBlank()) {
            signingKeyId = DEFAULT_SIGNING_KEY_ID;
        }
        previousVerificationKeys = previousVerificationKeys == null
                ? List.of()
                : List.copyOf(previousVerificationKeys);
    }

    public record VerificationKey(
            String keyId,
            String material
    ) {
    }
}
