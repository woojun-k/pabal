package com.polarishb.pabal.messenger.application.query.output;

import java.util.UUID;

public record MessageFileDto(
        UUID fileId,
        String name,
        String contentType,
        long size
) {
}
