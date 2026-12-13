package com.polarishb.pabal.messenger.application.query.output;

import java.util.List;
import java.util.UUID;

public record MessageReactionDto(
        String emoji,
        List<UUID> userIds
) {
}
