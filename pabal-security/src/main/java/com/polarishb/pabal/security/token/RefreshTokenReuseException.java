package com.polarishb.pabal.security.token;

import java.util.UUID;

class RefreshTokenReuseException extends InvalidRefreshTokenException {

    private final UUID reusedTokenId;

    RefreshTokenReuseException(UUID reusedTokenId, String message) {
        super(message);
        this.reusedTokenId = reusedTokenId;
    }

    UUID reusedTokenId() {
        return reusedTokenId;
    }
}
