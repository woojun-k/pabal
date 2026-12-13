package com.polarishb.pabal.security.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.OctetSequenceKey;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

record InternalJwtSigningKeys(
        OctetSequenceKey signingKey,
        List<OctetSequenceKey> verificationKeys
) {

    static final String PROPERTY_PREFIX = "pabal.security.jwt.internal-issuer";
    static final String BASE64_PREFIX = "base64:";
    static final int MIN_HS256_KEY_BYTES = 32;
    static final String KNOWN_SECRET_PLACEHOLDER = "0123456789".repeat(3) + "01";

    InternalJwtSigningKeys {
        verificationKeys = List.copyOf(verificationKeys);
    }

    static InternalJwtSigningKeys from(InternalJwtIssuerProperties properties) {
        OctetSequenceKey signingKey = key(
                properties.signingKeyId(),
                properties.signingMaterial(),
                PROPERTY_PREFIX + ".signing-material"
        );

        List<OctetSequenceKey> verificationKeys = new ArrayList<>();
        verificationKeys.add(signingKey);
        Set<String> keyIds = new HashSet<>();
        keyIds.add(signingKey.getKeyID());

        List<InternalJwtIssuerProperties.VerificationKey> previousKeys = properties.previousVerificationKeys();
        for (int index = 0; index < previousKeys.size(); index++) {
            String propertyPath = PROPERTY_PREFIX + ".previous-verification-keys[" + index + "]";
            InternalJwtIssuerProperties.VerificationKey previousKey = previousKeys.get(index);
            if (previousKey == null || previousKey.keyId() == null || previousKey.keyId().isBlank()) {
                throw new IllegalStateException(propertyPath + ".key-id must be configured");
            }
            if (!keyIds.add(previousKey.keyId())) {
                throw new IllegalStateException(
                        propertyPath + ".key-id '" + previousKey.keyId() + "' duplicates another internal issuer signing key id"
                );
            }
            verificationKeys.add(key(previousKey.keyId(), previousKey.material(), propertyPath + ".material"));
        }

        return new InternalJwtSigningKeys(signingKey, verificationKeys);
    }

    private static OctetSequenceKey key(String keyId, String material, String propertyPath) {
        return new OctetSequenceKey.Builder(keyBytes(material, propertyPath))
                .keyID(keyId)
                .keyUse(KeyUse.SIGNATURE)
                .algorithm(JWSAlgorithm.HS256)
                .build();
    }

    private static byte[] keyBytes(String material, String propertyPath) {
        if (material == null || material.isBlank()) {
            throw new IllegalStateException(
                    propertyPath + " must be configured when " + PROPERTY_PREFIX + ".enabled is true"
            );
        }
        if (KNOWN_SECRET_PLACEHOLDER.equals(material)) {
            throw new IllegalStateException(
                    propertyPath + " must not use the documented example placeholder as signing material"
            );
        }

        byte[] keyBytes = material.startsWith(BASE64_PREFIX)
                ? decodeBase64(material.substring(BASE64_PREFIX.length()), propertyPath)
                : material.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_HS256_KEY_BYTES) {
            throw new IllegalStateException(
                    propertyPath + " must contain at least " + MIN_HS256_KEY_BYTES + " bytes for HS256 signing"
            );
        }
        return keyBytes;
    }

    private static byte[] decodeBase64(String encoded, String propertyPath) {
        try {
            return Base64.getDecoder().decode(encoded.strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException(propertyPath + " has an invalid base64 signing material value", ex);
        }
    }
}
