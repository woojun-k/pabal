package com.polarishb.pabal.messenger.application.query.input;

import com.polarishb.pabal.common.cqrs.Query;

import java.util.UUID;

public record ReadMessageFileQuery(
        UUID tenantId,
        UUID chatRoomId,
        UUID fileId,
        UUID userId
) implements Query {}
