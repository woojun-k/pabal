package com.polarishb.pabal.messenger.api.query.http.response;

import java.util.UUID;

public record RoomMemberResponse(
        UUID userId,
        String name
) {
}
