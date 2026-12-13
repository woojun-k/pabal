package com.polarishb.pabal.messenger.api.query.http.response;

import java.util.List;
import java.util.UUID;

public record MessageReactionResponse(
        String emoji,
        List<UUID> userIds
) {
}
