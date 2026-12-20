package com.polarishb.pabal.security.token;

import com.polarishb.pabal.common.util.Sha256;

import java.util.regex.Pattern;

final class RefreshTokenHash {

    private static final Pattern REFRESH_TOKEN_PATTERN = Pattern.compile("[A-Za-z0-9_-]{43}");

    private RefreshTokenHash() {
    }

    static String of(String rawToken) {
        if (rawToken == null || !REFRESH_TOKEN_PATTERN.matcher(rawToken).matches()) {
            throw new InvalidRefreshTokenException("Invalid refresh token format");
        }
        return Sha256.hex(rawToken);
    }
}
