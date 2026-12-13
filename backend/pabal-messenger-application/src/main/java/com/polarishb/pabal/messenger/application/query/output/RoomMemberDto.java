package com.polarishb.pabal.messenger.application.query.output;

import java.util.UUID;

public record RoomMemberDto(
        UUID userId,
        String name
) {
}
