package com.polarishb.pabal.messenger.api.query.http.response;

import java.util.UUID;

public record MessageFileResponse(
        UUID fileId,
        String name,
        String contentType,
        long size
) {
}
