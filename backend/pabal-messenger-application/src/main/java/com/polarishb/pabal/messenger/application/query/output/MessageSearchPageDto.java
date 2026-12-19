package com.polarishb.pabal.messenger.application.query.output;

import java.util.List;
import java.util.UUID;

public record MessageSearchPageDto(
        List<FoundMessageDto> messages,
        UUID nextCursor,
        boolean hasNext
) {
}
