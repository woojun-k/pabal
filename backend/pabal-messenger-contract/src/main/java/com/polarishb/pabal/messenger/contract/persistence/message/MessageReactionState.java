package com.polarishb.pabal.messenger.contract.persistence.message;

import java.util.UUID;

public record MessageReactionState(
        UUID messageId,
        UUID userId,
        String emoji
) {
}
