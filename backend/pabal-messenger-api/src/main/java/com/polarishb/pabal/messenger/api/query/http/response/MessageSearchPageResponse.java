package com.polarishb.pabal.messenger.api.query.http.response;

import java.util.List;
import java.util.UUID;

public record MessageSearchPageResponse(
        List<FoundMessageResponse> messages,
        UUID nextCursor,
        boolean hasNext
) {
}
